package pe.vanguard.scn.proyecciones.dominio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.NegocioException;
import pe.vanguard.scn.proyecciones.comun.UuidV7;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio.Auditor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Factores externos del escenario: alta, edición, baja lógica, simulación sin guardar y datos de apoyo para el formulario. */
@ApplicationScoped
public class FactorServicio {

    @Inject
    Db db;
    @Inject
    EscenarioServicio escenarios;

    /** Lo que envía el formulario (o la IA, una vez aceptada la propuesta). */
    public record NuevoFactor(String tipo, String subtipo, String intensidad, String nombre, String descripcion,
                              Map<String, Object> alcance, LocalDate desde, LocalDate hasta, Double probabilidad,
                              Map<String, Object> parametros, String origen, UUID sugerenciaId, String fuente, Boolean activo) {
    }

    // ------------------------------------------------------------------ apoyo

    /** Catálogo de factores para el cultivo, lotes con sus fechas de poda y cianamida (para el factor PODA). */
    public Map<String, Object> contexto(UUID id) {
        Map<String, Object> esc = escenarios.detalle(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cultivo", esc.get("cultivoCodigo"));
        out.put("catalogo", Factores.catalogo());
        out.put("lotes", lotes(id));
        return out;
    }

    List<Map<String, Object>> lotes(UUID id) {
        return db.filas("""
                SELECT rlc.rlc_ui_id_lote_campania AS "id", rlc.rlc_v_fundo_nombre AS "fundo", rlc.rlc_v_sector_nombre AS "sector",
                       rlc.rlc_v_lote_codigo AS "lote", rlc.rlc_v_variedad_nombre AS "variedad", rlc.rlc_si_anio_productivo AS "anio",
                       rlc.rlc_de_area_ha AS "ha",
                       MAX(CASE WHEN efe.efe_v_tipo = 'PODA' THEN efe.efe_d_fecha END) AS "poda",
                       MAX(CASE WHEN efe.efe_v_tipo = 'CIANAMIDA' THEN efe.efe_d_fecha END) AS "cianamida",
                       MAX(CASE WHEN efe.efe_v_tipo = 'INICIO_COSECHA' THEN efe.efe_d_fecha END) AS "inicioCosecha",
                       (SELECT COALESCE(SUM(pse.pse_de_cantidad), 0) FROM sch_escenario.tt_pse_proyeccion_semanal pse
                         WHERE pse.pse_ui_id_escenario = ? AND pse.pse_ui_id_lote_campania = rlc.rlc_ui_id_lote_campania
                           AND pse.pse_bo_flg_eliminacion = FALSE) AS "kg"
                FROM sch_replica.tm_rlc_lote_campania rlc
                LEFT JOIN sch_escenario.tt_efe_evento_fenologico efe
                       ON efe.efe_ui_id_lote_campania = rlc.rlc_ui_id_lote_campania AND efe.efe_ui_id_escenario = ?
                      AND efe.efe_bo_flg_eliminacion = FALSE
                WHERE rlc.rlc_ui_id_lote_campania IN (SELECT DISTINCT pse_ui_id_lote_campania FROM sch_escenario.tt_pse_proyeccion_semanal
                                                       WHERE pse_ui_id_escenario = ? AND pse_bo_flg_eliminacion = FALSE)
                GROUP BY rlc.rlc_ui_id_lote_campania, rlc.rlc_v_fundo_nombre, rlc.rlc_v_sector_nombre, rlc.rlc_v_lote_codigo,
                         rlc.rlc_v_variedad_nombre, rlc.rlc_si_anio_productivo, rlc.rlc_de_area_ha
                ORDER BY rlc.rlc_v_fundo_nombre, rlc.rlc_v_sector_nombre, rlc.rlc_v_lote_codigo
                """, id, id, id);
    }

    // ------------------------------------------------------------------ edición

    private void exigirEditable(UUID id) {
        Map<String, Object> esc = db.fila("""
                SELECT esc_v_estado AS "estado" FROM sch_escenario.tt_esc_escenario WHERE esc_ui_id_escenario = ? FOR UPDATE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El escenario"));
        if (!"VALIDADO".equals(esc.get("estado"))) {
            throw NegocioException.invalido("Solo se pueden agregar o cambiar factores en un escenario VALIDADO (confirmado y sin publicar).");
        }
    }

    public Map<String, Object> crear(UUID id, NuevoFactor b, Auditor a) {
        exigirEditable(id);
        Map<String, Object> f = normalizar(id, b);
        int orden = ((Number) db.fila("""
                SELECT COALESCE(MAX(fes_i_orden), 0) + 1 AS "o" FROM sch_escenario.tt_fes_factor_escenario WHERE fes_ui_id_escenario = ?
                """, id).get().get("o")).intValue();
        db.ejecutar("""
                INSERT INTO sch_escenario.tt_fes_factor_escenario
                    (fes_ui_id_factor_escenario, fes_ui_id_escenario, fes_i_orden, fes_v_tipo, fes_v_subtipo, fes_v_intensidad, fes_v_nombre,
                     fes_v_descripcion, fes_js_alcance, fes_d_fecha_desde, fes_d_fecha_hasta, fes_de_probabilidad, fes_js_parametros,
                     fes_v_origen, fes_ui_id_sugerencia_ia, fes_v_fuente, fes_bo_flg_activo,
                     fes_v_usuario_creacion, fes_v_usuario_modificacion, fes_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?)
                """, UuidV7.nuevo(), id, orden, f.get("tipo"), f.get("subtipo"), f.get("intensidad"), f.get("nombre"), f.get("descripcion"),
                db.json(f.get("alcance")), fecha(f.get("desde")), fecha(f.get("hasta")), f.get("probabilidad"), db.json(f.get("parametros")),
                f.get("origen"), f.get("sugerenciaId"), f.get("fuente"), f.get("activo"), a.usuario(), a.usuario(), a.ip());
        escenarios.recalcular(id, a);
        return escenarios.curva(id);
    }

    public Map<String, Object> actualizar(UUID id, UUID factor, NuevoFactor b, Auditor a) {
        exigirEditable(id);
        Map<String, Object> actual = db.fila("""
                SELECT fes_v_origen AS "origen", fes_ui_id_sugerencia_ia AS "sugerenciaId" FROM sch_escenario.tt_fes_factor_escenario
                WHERE fes_ui_id_factor_escenario = ? AND fes_ui_id_escenario = ? AND fes_bo_flg_eliminacion = FALSE
                """, factor, id).orElseThrow(() -> NegocioException.noEncontrado("El factor"));
        // el origen (MANUAL o IA) se conserva al editar
        NuevoFactor c = new NuevoFactor(b.tipo(), b.subtipo(), b.intensidad(), b.nombre(), b.descripcion(), b.alcance(), b.desde(), b.hasta(),
                b.probabilidad(), b.parametros(), (String) actual.get("origen"), (UUID) actual.get("sugerenciaId"), b.fuente(), b.activo());
        Map<String, Object> f = normalizar(id, c);
        db.ejecutar("""
                UPDATE sch_escenario.tt_fes_factor_escenario
                   SET fes_v_tipo = ?, fes_v_subtipo = ?, fes_v_intensidad = ?, fes_v_nombre = ?, fes_v_descripcion = ?,
                       fes_js_alcance = CAST(? AS jsonb), fes_d_fecha_desde = ?, fes_d_fecha_hasta = ?, fes_de_probabilidad = ?,
                       fes_js_parametros = CAST(? AS jsonb), fes_v_fuente = ?, fes_bo_flg_activo = ?,
                       fes_v_usuario_modificacion = ?, fes_dt_fecha_modificacion = CURRENT_TIMESTAMP, fes_v_ip = ?
                 WHERE fes_ui_id_factor_escenario = ?
                """, f.get("tipo"), f.get("subtipo"), f.get("intensidad"), f.get("nombre"), f.get("descripcion"), db.json(f.get("alcance")),
                fecha(f.get("desde")), fecha(f.get("hasta")), f.get("probabilidad"), db.json(f.get("parametros")), f.get("fuente"), f.get("activo"),
                a.usuario(), a.ip(), factor);
        escenarios.recalcular(id, a);
        return escenarios.curva(id);
    }

    public Map<String, Object> eliminar(UUID id, UUID factor, Auditor a) {
        exigirEditable(id);
        int n = db.ejecutar("""
                UPDATE sch_escenario.tt_fes_factor_escenario
                   SET fes_bo_flg_eliminacion = TRUE, fes_v_usuario_eliminacion = ?, fes_dt_fecha_eliminacion = CURRENT_TIMESTAMP,
                       fes_v_usuario_modificacion = ?, fes_dt_fecha_modificacion = CURRENT_TIMESTAMP, fes_v_ip = ?
                 WHERE fes_ui_id_factor_escenario = ? AND fes_ui_id_escenario = ? AND fes_bo_flg_eliminacion = FALSE
                """, a.usuario(), a.usuario(), a.ip(), factor, id);
        if (n == 0) {
            throw NegocioException.noEncontrado("El factor");
        }
        escenarios.recalcular(id, a);
        return escenarios.curva(id);
    }

    private static LocalDate fecha(Object o) {
        return o == null ? Factores.SIN_FECHA : (LocalDate) o;
    }

    // ------------------------------------------------------------------ simulación

    /**
     * Calcula, sin guardar, cómo quedaría la curva con los factores candidatos agregados al final.
     * Devuelve las curvas totales en kg base (sin factores, actual y con candidatos) y el impacto de cada candidato.
     */
    public Map<String, Object> simular(UUID id, List<NuevoFactor> candidatos) {
        return simular(id, candidatos, null);
    }

    /** Igual que simular, dejando fuera un factor guardado (el que se está editando) para no contarlo dos veces. */
    public Map<String, Object> simular(UUID id, List<NuevoFactor> candidatos, UUID excluir) {
        Map<String, Object> esc = escenarios.detalle(id);
        Map<String, Object> cam = escenarios.campania((UUID) esc.get("campaniaId"));
        List<Factores.Factor> actuales = escenarios.filasFactores(id).stream().filter(f -> Boolean.TRUE.equals(f.get("activo")))
                .filter(f -> excluir == null || !excluir.equals(f.get("id")))
                .map(escenarios::aFactor).toList();
        List<Factores.Factor> todos = new ArrayList<>(actuales);
        List<String> errores = new ArrayList<>();
        for (int i = 0; i < candidatos.size(); i++) {
            try {
                Map<String, Object> f = normalizar(id, candidatos.get(i));
                f.put("id", "c" + i);
                todos.add(escenarios.aFactor(f));
            } catch (NegocioException e) {
                errores.add("Propuesta " + (i + 1) + ": " + e.getMessage());
            }
        }
        EscenarioServicio.Calculo base = escenarios.calcular(id, cam, actuales);
        EscenarioServicio.Calculo con = escenarios.calcular(id, cam, todos);
        int n = base.semanas().size();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("semanas", base.semanas().stream().map(LocalDate::toString).toList());
        out.put("sinFactores", redondear(sumar(base.manual(), n)));
        out.put("actual", redondear(sumar(base.fin(), n)));
        out.put("propuesta", redondear(sumar(con.fin(), n)));
        List<Map<String, Object>> imp = new ArrayList<>();
        for (Factores.Impacto x : con.impactos()) {
            if (x.id() instanceof String s && s.startsWith("c")) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("indice", Integer.parseInt(s.substring(1)));
                m.put("impactoKg", Math.round(x.kg()));
                m.put("impactoPct", Math.round(x.pct() * 100) / 100.0);
                m.put("kgMovidos", Math.round(x.movidos()));
                imp.add(m);
            }
        }
        out.put("impactos", imp);
        out.put("errores", errores);
        return out;
    }

    private static double[] sumar(List<double[]> l, int n) {
        double[] s = new double[n];
        for (double[] v : l) {
            for (int i = 0; i < n; i++) {
                s[i] += v[i];
            }
        }
        return s;
    }

    private static double[] redondear(double[] a) {
        double[] r = new double[a.length];
        for (int i = 0; i < a.length; i++) {
            r[i] = Math.round(a[i] * 100) / 100.0;
        }
        return r;
    }

    // ------------------------------------------------------------------ validación

    private static final Set<String> CLAVES_ALCANCE = Set.of("fundo", "sector", "variedad", "anio");

    private static double rango(Map<String, Object> p, String k, double min, double max, String nombre) {
        Object o = p.get(k);
        double v;
        if (o == null || "".equals(o)) {
            v = 0;
        } else if (o instanceof Number n) {
            v = n.doubleValue();
        } else {
            try {
                v = Double.parseDouble(o.toString());
            } catch (NumberFormatException e) {
                throw NegocioException.invalido(nombre + " debe ser un número.");
            }
        }
        if (Double.isNaN(v) || v < min || v > max) {
            throw NegocioException.invalido(nombre + " debe estar entre " + fmt(min) + " y " + fmt(max) + ".");
        }
        return Math.round(v * 100) / 100.0;
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private static String texto(String s, int max) {
        String t = s == null ? "" : s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    /** Valida y deja el factor en forma canónica (lo que se guarda en BD). */
    Map<String, Object> normalizar(UUID id, NuevoFactor b) {
        String tipo = b.tipo() == null ? "" : b.tipo().trim().toUpperCase();
        if (!Factores.TIPOS.contains(tipo)) {
            throw NegocioException.invalido("Tipo de factor no válido: " + b.tipo() + ".");
        }
        String nombre = texto(b.nombre(), 150);
        if (nombre.isEmpty()) {
            throw NegocioException.invalido("El factor necesita un nombre.");
        }
        LocalDate desde = b.desde(), hasta = b.hasta();
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            throw NegocioException.invalido("La fecha hasta no puede ser anterior a la fecha desde.");
        }
        double prob = b.probabilidad() == null ? 100 : b.probabilidad();
        if (prob < 0 || prob > 100) {
            throw NegocioException.invalido("La probabilidad debe estar entre 0 y 100.");
        }
        Map<String, Object> pin = b.parametros() == null ? Map.of() : b.parametros();
        Map<String, Object> par = new LinkedHashMap<>();
        Map<String, Object> alcance = new LinkedHashMap<>();
        for (String k : List.of("fundo", "sector", "variedad", "anio")) {
            Object v = b.alcance() == null ? null : b.alcance().get(k);
            alcance.put(k, v == null || "".equals(v) ? "*" : v.toString());
        }
        if (b.alcance() != null) {
            for (String k : b.alcance().keySet()) {
                if (!CLAVES_ALCANCE.contains(k)) {
                    throw NegocioException.invalido("Alcance no válido: " + k + ".");
                }
            }
        }
        if ("PODA".equals(tipo)) {
            Map<String, Double> lotes = new LinkedHashMap<>();
            Map<String, String> fechas = new LinkedHashMap<>();
            Set<String> validos = new java.util.HashSet<>();
            lotes(id).forEach(l -> validos.add(l.get("id").toString()));
            if (pin.get("lotes") instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    String k = e.getKey().toString();
                    if (!validos.contains(k)) {
                        throw NegocioException.invalido("El lote " + k + " no está en este escenario.");
                    }
                    if (e.getValue() == null) {
                        continue;
                    }
                    double d = rango(Map.of("d", e.getValue()), "d", -90, 90, "El cambio de poda");
                    if (d != 0) {
                        lotes.put(k, d);
                    }
                }
            }
            if (pin.get("fechas") instanceof Map<?, ?> m) {
                m.forEach((k, v) -> {
                    if (lotes.containsKey(k.toString()) && v != null) {
                        fechas.put(k.toString(), v.toString());
                    }
                });
            }
            if (lotes.isEmpty()) {
                throw NegocioException.invalido("Indica al menos un lote con su nueva fecha de poda o los días de cambio.");
            }
            par.put("lotes", lotes);
            par.put("fechas", fechas);
        } else {
            par.put("dias", rango(pin, "dias", -60, 60, "El desplazamiento"));
            par.put("volumenPct", rango(pin, "volumenPct", -90, 50, "El cambio de volumen"));
            par.put("capacidadPct", rango(pin, "capacidadPct", 0, 100, "La cosecha perdida"));
            par.put("recuperaPct", rango(pin, "recuperaPct", 0, 100, "La recuperación"));
            par.put("semanasRecuperacion", (int) rango(pin, "semanasRecuperacion", 0, 8, "Las semanas de recuperación"));
            boolean hayEfecto = (double) par.get("dias") != 0 || (double) par.get("volumenPct") != 0 || (double) par.get("capacidadPct") != 0;
            if (!hayEfecto) {
                throw NegocioException.invalido("El factor no tiene efecto: indica días, % de volumen o % de cosecha perdida.");
            }
            if ((double) par.get("capacidadPct") > 0 && (desde == null || hasta == null)) {
                throw NegocioException.invalido("Una huelga o pérdida de capacidad necesita fecha desde y hasta.");
            }
        }
        String origen = b.origen() == null || b.origen().isBlank() ? "MANUAL" : b.origen().trim().toUpperCase();
        if (!List.of("MANUAL", "IA").contains(origen)) {
            throw NegocioException.invalido("Origen no válido.");
        }
        Map<String, Object> f = new HashMap<>();
        f.put("tipo", tipo);
        f.put("subtipo", texto(b.subtipo(), 30).toUpperCase());
        f.put("intensidad", texto(b.intensidad(), 20).toUpperCase());
        f.put("nombre", nombre);
        f.put("descripcion", texto(b.descripcion(), 1000));
        f.put("alcance", alcance);
        f.put("desde", desde);
        f.put("hasta", hasta);
        f.put("probabilidad", BigDecimal.valueOf(prob).setScale(2, RoundingMode.HALF_UP));
        f.put("parametros", par);
        f.put("origen", origen);
        f.put("sugerenciaId", b.sugerenciaId() == null ? new UUID(0, 0) : b.sugerenciaId());
        f.put("fuente", texto(b.fuente(), 300));
        f.put("activo", b.activo() == null || b.activo());
        return f;
    }
}
