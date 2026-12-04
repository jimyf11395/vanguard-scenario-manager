package pe.vanguard.scn.proyecciones.dominio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.NegocioException;
import pe.vanguard.scn.proyecciones.comun.UuidV7;
import pe.vanguard.scn.proyecciones.dominio.lectura.Lectura;
import pe.vanguard.scn.proyecciones.integracion.Outbox;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/** Escenarios versionados: estados, curva semanal, ajustes del simulador, publicación y exportación. */
@ApplicationScoped
public class EscenarioServicio {

    public record Auditor(String usuario, String ip) {
    }

    @Inject
    Db db;
    @Inject
    Etapas etapas;
    @Inject
    Outbox outbox;
    @Inject
    ObjectMapper mapper;

    // ------------------------------------------------------------------ campaña (réplica)

    public List<Map<String, Object>> campanias() {
        return db.filas("""
                SELECT rcp_ui_id_campania AS "id", rcp_v_codigo AS "codigo", rcp_v_nombre AS "nombre",
                       rcp_v_cultivo_codigo AS "cultivoCodigo", rcp_v_cultivo_nombre AS "cultivoNombre",
                       rcp_v_unidad_negocio AS "unidadNegocio", rcp_d_fecha_inicio AS "fechaInicio", rcp_d_fecha_fin AS "fechaFin",
                       rcp_v_unidad_comercial AS "unidadComercial", rcp_de_kg_unidad_comercial AS "kgUnidadComercial",
                       rcp_v_etiqueta_sector AS "etiquetaSector",
                       (SELECT COUNT(1) FROM sch_replica.tm_rlc_lote_campania rlc
                         WHERE rlc.rlc_ui_id_campania = rcp.rcp_ui_id_campania AND rlc.rlc_bo_flg_eliminacion = FALSE) AS "lotes"
                FROM sch_replica.tm_rcp_campania rcp
                WHERE rcp_bo_flg_eliminacion = FALSE
                ORDER BY rcp_d_fecha_inicio DESC
                """);
    }

    public Map<String, Object> campania(UUID id) {
        return db.fila("""
                SELECT rcp_ui_id_campania AS "id", rcp_v_codigo AS "codigo", rcp_v_nombre AS "nombre",
                       rcp_v_cultivo_codigo AS "cultivoCodigo", rcp_v_cultivo_nombre AS "cultivoNombre",
                       rcp_v_unidad_negocio AS "unidadNegocio", rcp_d_fecha_inicio AS "fechaInicio", rcp_d_fecha_fin AS "fechaFin",
                       rcp_v_unidad_comercial AS "unidadComercial", rcp_de_kg_unidad_comercial AS "kgUnidadComercial",
                       rcp_v_etiqueta_sector AS "etiquetaSector"
                FROM sch_replica.tm_rcp_campania WHERE rcp_ui_id_campania = ? AND rcp_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.invalido(
                "La campaña no está disponible en proyecciones. Si se acaba de crear en el maestro, espera unos segundos."));
    }

    // ------------------------------------------------------------------ estados

    public UUID crear(UUID campania, String tipo, LocalDate corte, String nombreOrigen, String etapaBase, Auditor a) {
        String t = tipo == null ? "FORECAST" : tipo.toUpperCase();
        if (!List.of("PRESUPUESTO", "FORECAST").contains(t)) {
            throw NegocioException.invalido("El tipo de escenario debe ser PRESUPUESTO o FORECAST.");
        }
        LocalDate c = corte == null ? LocalDate.now() : corte;
        int version = ((Number) db.fila("""
                SELECT COALESCE(MAX(esc_si_version), 0) + 1 AS "v" FROM sch_escenario.tt_esc_escenario
                WHERE esc_ui_id_campania = ? AND esc_v_tipo = ? AND esc_d_fecha_corte = ?
                """, campania, t, c).get().get("v")).intValue();
        String nombre = ("PRESUPUESTO".equals(t) ? "PPTO " : "FC ") + c.format(DateTimeFormatter.ofPattern("yyyy-MM")) + " v" + version;
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_escenario.tt_esc_escenario
                    (esc_ui_id_escenario, esc_ui_id_campania, esc_v_tipo, esc_d_fecha_corte, esc_si_version, esc_v_nombre,
                     esc_v_nombre_origen, esc_v_etapa_base, esc_v_usuario_creacion, esc_v_usuario_modificacion, esc_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, campania, t, c, (short) version, nombre, nombreOrigen.length() > 100 ? nombreOrigen.substring(0, 100) : nombreOrigen,
                etapaBase, a.usuario(), a.usuario(), a.ip());
        historial(id, "", "BORRADOR", "Escenario creado desde importación.", a);
        return id;
    }

    public void cambiarEstado(UUID id, String desde, String hacia, String comentario, Auditor a) {
        int n = db.ejecutar("""
                UPDATE sch_escenario.tt_esc_escenario SET esc_v_estado = ?, esc_v_usuario_modificacion = ?,
                       esc_dt_fecha_modificacion = CURRENT_TIMESTAMP, esc_v_ip = ?
                WHERE esc_ui_id_escenario = ? AND esc_v_estado = ?
                """, hacia, a.usuario(), a.ip(), id, desde);
        if (n == 0) {
            throw NegocioException.invalido("El escenario no está en estado " + desde + ".");
        }
        historial(id, desde, hacia, comentario, a);
    }

    private void historial(UUID esc, String desde, String hacia, String comentario, Auditor a) {
        db.ejecutar("""
                INSERT INTO sch_escenario.ta_ees_escenario_estado
                    (ees_ui_id_escenario_estado, ees_ui_id_escenario, ees_v_estado_anterior, ees_v_estado_nuevo, ees_v_comentario,
                     ees_v_usuario_creacion, ees_v_usuario_modificacion, ees_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, UuidV7.nuevo(), esc, desde, hacia, comentario == null ? "" : comentario.length() > 500 ? comentario.substring(0, 500) : comentario,
                a.usuario(), a.usuario(), a.ip());
    }

    private static final String SQL_ESC = """
            SELECT esc.esc_ui_id_escenario AS "id", esc.esc_ui_id_campania AS "campaniaId", esc.esc_v_tipo AS "tipo",
                   esc.esc_d_fecha_corte AS "fechaCorte", esc.esc_si_version AS "version", esc.esc_v_nombre AS "nombre",
                   esc.esc_v_nombre_origen AS "nombreOrigen", esc.esc_v_estado AS "estado", esc.esc_v_etapa_base AS "etapaBase",
                   esc.esc_v_usuario_creacion AS "creadoPor", esc.esc_dt_fecha_creacion AS "creadoEn",
                   esc.esc_v_usuario_modificacion AS "modificadoPor", esc.esc_dt_fecha_modificacion AS "modificadoEn",
                   rcp.rcp_v_cultivo_codigo AS "cultivoCodigo", rcp.rcp_v_cultivo_nombre AS "cultivoNombre",
                   rcp.rcp_v_codigo AS "campaniaCodigo", rcp.rcp_v_unidad_negocio AS "unidadNegocio",
                   (SELECT COALESCE(SUM(pse.pse_de_cantidad), 0) FROM sch_escenario.tt_pse_proyeccion_semanal pse
                     WHERE pse.pse_ui_id_escenario = esc.esc_ui_id_escenario AND pse.pse_bo_flg_eliminacion = FALSE) AS "totalKgBase",
                   (SELECT COUNT(DISTINCT pse.pse_ui_id_lote_campania) FROM sch_escenario.tt_pse_proyeccion_semanal pse
                     WHERE pse.pse_ui_id_escenario = esc.esc_ui_id_escenario AND pse.pse_bo_flg_eliminacion = FALSE) AS "lotes",
                   (SELECT COUNT(1) FROM sch_escenario.tt_aju_ajuste_curva aju
                     WHERE aju.aju_ui_id_escenario = esc.esc_ui_id_escenario AND aju.aju_bo_flg_eliminacion = FALSE) AS "ajustes",
                   (SELECT imp.imp_ui_id_importacion FROM sch_importacion.tt_imp_importacion imp
                     WHERE imp.imp_ui_id_escenario = esc.esc_ui_id_escenario ORDER BY imp.imp_dt_fecha_creacion DESC LIMIT 1) AS "importacionId"
            FROM sch_escenario.tt_esc_escenario esc
            JOIN sch_replica.tm_rcp_campania rcp ON rcp.rcp_ui_id_campania = esc.esc_ui_id_campania
            """;

    public List<Map<String, Object>> listar(UUID campania, boolean incluirArchivados) {
        List<Map<String, Object>> l = db.filas(SQL_ESC + """
                WHERE esc.esc_bo_flg_eliminacion = FALSE AND (CAST(? AS uuid) IS NULL OR esc.esc_ui_id_campania = ?)
                  AND (? OR esc.esc_v_estado <> 'ARCHIVADO')
                ORDER BY esc.esc_d_fecha_corte DESC, esc.esc_si_version DESC
                """, campania, campania, incluirArchivados);
        l.forEach(this::agregarExportable);
        return l;
    }

    public Map<String, Object> detalle(UUID id) {
        Map<String, Object> e = db.fila(SQL_ESC + " WHERE esc.esc_ui_id_escenario = ?", id)
                .orElseThrow(() -> NegocioException.noEncontrado("El escenario"));
        agregarExportable(e);
        e.put("historial", db.filas("""
                SELECT ees_v_estado_anterior AS "desde", ees_v_estado_nuevo AS "hacia", ees_v_comentario AS "comentario",
                       ees_v_usuario_creacion AS "usuario", ees_dt_fecha_creacion AS "fecha"
                FROM sch_escenario.ta_ees_escenario_estado WHERE ees_ui_id_escenario = ? ORDER BY ees_dt_fecha_creacion
                """, id));
        return e;
    }

    private void agregarExportable(Map<String, Object> e) {
        Map<String, Double> f = etapas.factoresDesde((String) e.get("cultivoCodigo"), (String) e.get("etapaBase"));
        double base = ((BigDecimal) e.get("totalKgBase")).doubleValue();
        e.put("totalKgExportable", f.containsKey("KG_EXPORTABLE") ? Math.round(base * f.get("KG_EXPORTABLE")) : null);
    }

    public Map<String, Object> publicar(UUID id, String comentario, Auditor a) {
        Map<String, Object> e = detalle(id);
        cambiarEstado(id, "VALIDADO", "PUBLICADO", comentario, a);
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("escenarioId", id.toString());
        ev.put("campaniaId", e.get("campaniaId").toString());
        ev.put("cultivo", e.get("cultivoCodigo"));
        ev.put("nombre", e.get("nombre"));
        ev.put("tipo", e.get("tipo"));
        ev.put("fechaCorte", e.get("fechaCorte").toString());
        ev.put("etapaBase", e.get("etapaBase"));
        ev.put("totalKgBase", e.get("totalKgBase"));
        ev.put("totalKgExportable", e.get("totalKgExportable"));
        ev.put("publicadoPor", a.usuario());
        outbox.encolar("proyecciones.escenario.publicado.v1", id.toString(), ev, a.usuario(), a.ip());
        return detalle(id);
    }

    public Map<String, Object> archivar(UUID id, String comentario, Auditor a) {
        Map<String, Object> e = detalle(id);
        String estado = (String) e.get("estado");
        if ("ARCHIVADO".equals(estado)) {
            throw NegocioException.invalido("El escenario ya está archivado.");
        }
        cambiarEstado(id, estado, "ARCHIVADO", comentario, a);
        return detalle(id);
    }

    // ------------------------------------------------------------------ curva

    record SerieLote(UUID lca, String fundo, String sector, String variedad, int anio, double[] original, double[] cantidad, String lote) {
    }

    List<LocalDate> semanasCampania(UUID escenario, Map<String, Object> cam) {
        LocalDate ini = Lectura.lunes((LocalDate) cam.get("fechaInicio"));
        LocalDate fin = (LocalDate) cam.get("fechaFin");
        Map<String, Object> mm = db.fila("""
                SELECT MIN(pse_d_semana_inicio) AS "min", MAX(pse_d_semana_inicio) AS "max"
                FROM sch_escenario.tt_pse_proyeccion_semanal WHERE pse_ui_id_escenario = ? AND pse_bo_flg_eliminacion = FALSE
                """, escenario).orElse(Map.of());
        if (mm.get("min") instanceof LocalDate mn && mn.isBefore(ini)) {
            ini = mn;
        }
        if (mm.get("max") instanceof LocalDate mx && mx.isAfter(fin)) {
            fin = mx;
        }
        List<LocalDate> s = new ArrayList<>();
        for (LocalDate d = ini; !d.isAfter(fin); d = d.plusWeeks(1)) {
            s.add(d);
        }
        return s;
    }

    List<SerieLote> series(UUID escenario, List<LocalDate> semanas) {
        Map<LocalDate, Integer> idx = new HashMap<>();
        for (int i = 0; i < semanas.size(); i++) {
            idx.put(semanas.get(i), i);
        }
        Map<UUID, SerieLote> m = new LinkedHashMap<>();
        for (Map<String, Object> f : db.filas("""
                SELECT id_lote_campania AS "lca", fundo AS "fundo", sector AS "sector", variedad AS "variedad", lote AS "lote",
                       rlc.rlc_si_anio_productivo AS "anio", semana_inicio AS "semana",
                       cantidad_original AS "original", cantidad AS "cantidad"
                FROM sch_consulta.uvw_proyeccion_lote v
                JOIN sch_replica.tm_rlc_lote_campania rlc ON rlc.rlc_ui_id_lote_campania = v.id_lote_campania
                WHERE v.id_escenario = ?
                ORDER BY fundo, sector, lote
                """, escenario)) {
            SerieLote s = m.computeIfAbsent((UUID) f.get("lca"), k -> new SerieLote(k, (String) f.get("fundo"), (String) f.get("sector"),
                    (String) f.get("variedad"), ((Number) f.get("anio")).intValue(), new double[semanas.size()], new double[semanas.size()],
                    (String) f.get("lote")));
            Integer i = idx.get((LocalDate) f.get("semana"));
            if (i != null) {
                s.original()[i] += ((BigDecimal) f.get("original")).doubleValue();
                s.cantidad()[i] += ((BigDecimal) f.get("cantidad")).doubleValue();
            }
        }
        return new ArrayList<>(m.values());
    }

    public Map<String, Object> curva(UUID id) {
        Map<String, Object> esc = detalle(id);
        Map<String, Object> cam = campania((UUID) esc.get("campaniaId"));
        List<Map<String, Object>> filasFactores = filasFactores(id);
        Calculo calc = calcular(id, cam, filasFactores.stream().filter(f -> Boolean.TRUE.equals(f.get("activo"))).map(this::aFactor).toList());
        List<LocalDate> semanas = calc.semanas();
        Map<String, Map<String, Object>> grupos = new LinkedHashMap<>();
        for (int j = 0; j < calc.series().size(); j++) {
            SerieLote s = calc.series().get(j);
            double[] manual = calc.manual().get(j);
            String k = s.fundo() + "|" + s.sector() + "|" + s.variedad() + "|" + s.anio();
            Map<String, Object> g = grupos.computeIfAbsent(k, x -> {
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("fundo", s.fundo());
                n.put("sector", s.sector());
                n.put("variedad", s.variedad());
                n.put("anio", s.anio());
                n.put("lotes", 0);
                n.put("original", new double[semanas.size()]);
                n.put("ajustado", new double[semanas.size()]);
                n.put("factores", new double[semanas.size()]);
                return n;
            });
            g.put("lotes", (int) g.get("lotes") + 1);
            double[] o = (double[]) g.get("original");
            double[] c = (double[]) g.get("ajustado");
            double[] fx = (double[]) g.get("factores");
            for (int i = 0; i < semanas.size(); i++) {
                o[i] += s.original()[i];
                c[i] += s.cantidad()[i];
                fx[i] += s.cantidad()[i] - manual[i];
            }
        }
        for (Map<String, Object> g : grupos.values()) {
            g.put("original", redondear((double[]) g.get("original")));
            g.put("ajustado", redondear((double[]) g.get("ajustado")));
            g.put("factores", redondear((double[]) g.get("factores")));
        }
        Map<Object, Factores.Impacto> imp = new HashMap<>();
        calc.impactos().forEach(x -> imp.put(x.id(), x));
        for (Map<String, Object> f : filasFactores) {
            Factores.Impacto x = imp.get(f.get("id"));
            f.put("impactoKg", x == null ? 0 : Math.round(x.kg()));
            f.put("impactoPct", x == null ? 0 : Math.round(x.pct() * 100) / 100.0);
            f.put("kgMovidos", x == null ? 0 : Math.round(x.movidos()));
            f.put("impactoSemanal", x == null ? new double[0] : redondear(x.delta()));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("escenario", esc);
        out.put("campania", cam);
        out.put("etapas", etapas.describir((String) cam.get("cultivoCodigo"), (String) esc.get("etapaBase")));
        out.put("semanas", semanas.stream().map(LocalDate::toString).toList());
        out.put("grupos", grupos.values());
        out.put("ajustes", ajustes(id));
        out.put("factores", filasFactores);
        return out;
    }

    private static double[] redondear(double[] a) {
        double[] r = new double[a.length];
        for (int i = 0; i < a.length; i++) {
            r[i] = Math.round(a[i] * 100) / 100.0;
        }
        return r;
    }

    public List<Map<String, Object>> ajustes(UUID id) {
        return db.filas("""
                SELECT aju_i_orden AS "orden", aju_v_tipo AS "tipo", aju_js_filtro AS "filtro", aju_d_semana_inicio AS "semana",
                       aju_de_valor AS "valor", aju_v_comentario AS "comentario", aju_v_usuario_creacion AS "usuario",
                       aju_dt_fecha_creacion AS "fecha"
                FROM sch_escenario.tt_aju_ajuste_curva
                WHERE aju_ui_id_escenario = ? AND aju_bo_flg_eliminacion = FALSE ORDER BY aju_i_orden
                """, id);
    }

    // ------------------------------------------------------------------ ajustes del simulador

    public record NuevoAjuste(String tipo, Map<String, Object> filtro, LocalDate semana, Double valor, String comentario) {
    }

    public Map<String, Object> ajustar(UUID id, NuevoAjuste b, Auditor a) {
        Map<String, Object> esc = db.fila("""
                SELECT esc_v_estado AS "estado" FROM sch_escenario.tt_esc_escenario WHERE esc_ui_id_escenario = ? FOR UPDATE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El escenario"));
        if (!"VALIDADO".equals(esc.get("estado"))) {
            throw NegocioException.invalido("Solo se puede ajustar un escenario VALIDADO (confirmado y sin publicar).");
        }
        String tipo = b.tipo() == null ? "" : b.tipo().toUpperCase();
        if (!List.of("DESPLAZAMIENTO", "ESCALA", "PUNTO", "RESTABLECER").contains(tipo)) {
            throw NegocioException.invalido("Tipo de ajuste no válido.");
        }
        double valor = b.valor() == null ? 0 : b.valor();
        if ("DESPLAZAMIENTO".equals(tipo) && Math.abs(valor) > 60) {
            throw NegocioException.invalido("El desplazamiento máximo es de 60 días.");
        }
        if ("ESCALA".equals(tipo) && (valor < 0.1 || valor > 3)) {
            throw NegocioException.invalido("El factor de volumen debe estar entre 0.1 y 3.");
        }
        if ("PUNTO".equals(tipo) && (b.semana() == null || valor < 0)) {
            throw NegocioException.invalido("Un ajuste de punto necesita la semana y un valor mayor o igual a 0.");
        }
        Map<String, Object> filtro = new LinkedHashMap<>();
        for (String k : List.of("fundo", "sector", "variedad", "anio")) {
            Object v = b.filtro() == null ? null : b.filtro().get(k);
            filtro.put(k, v == null || "".equals(v) ? "*" : v);
        }
        int orden = ((Number) db.fila("""
                SELECT COALESCE(MAX(aju_i_orden), 0) + 1 AS "o" FROM sch_escenario.tt_aju_ajuste_curva WHERE aju_ui_id_escenario = ?
                """, id).get().get("o")).intValue();
        db.ejecutar("""
                INSERT INTO sch_escenario.tt_aju_ajuste_curva
                    (aju_ui_id_ajuste_curva, aju_ui_id_escenario, aju_i_orden, aju_v_tipo, aju_js_filtro, aju_d_semana_inicio, aju_de_valor,
                     aju_v_comentario, aju_v_usuario_creacion, aju_v_usuario_modificacion, aju_v_ip)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?)
                """, UuidV7.nuevo(), id, orden, tipo, db.json(filtro), b.semana() == null ? LocalDate.of(1900, 1, 1) : Lectura.lunes(b.semana()),
                BigDecimal.valueOf(valor).setScale(4, RoundingMode.HALF_UP), b.comentario() == null ? "" : b.comentario(),
                a.usuario(), a.usuario(), a.ip());
        recalcular(id, a);
        return curva(id);
    }

    /** Reaplica todos los ajustes sobre la cantidad original y guarda la cantidad ajustada por lote y semana. */
    /** Curva por lote después de los ajustes manuales (manual) y después de los factores (fin), con el impacto de cada factor. */
    record Calculo(List<LocalDate> semanas, List<SerieLote> series, List<double[]> manual, List<double[]> fin, List<Factores.Impacto> impactos) {
    }

    Calculo calcular(UUID id, Map<String, Object> cam, List<Factores.Factor> factores) {
        List<LocalDate> semanas = semanasCampania(id, cam);
        Map<LocalDate, Integer> idx = new HashMap<>();
        for (int i = 0; i < semanas.size(); i++) {
            idx.put(semanas.get(i), i);
        }
        List<SerieLote> series = series(id, semanas);
        List<Simulador.Lote> lotes = new ArrayList<>();
        for (SerieLote s : series) {
            lotes.add(new Simulador.Lote(s.fundo(), s.sector(), s.variedad(), s.anio(), s.original()));
        }
        List<Simulador.Ajuste> aj = new ArrayList<>();
        for (Map<String, Object> x : ajustes(id)) {
            Map<String, Object> f = mapper.convertValue((JsonNode) x.get("filtro"), Map.class);
            Integer w = idx.get((LocalDate) x.get("semana"));
            aj.add(new Simulador.Ajuste((String) x.get("tipo"), Simulador.Filtro.de(f), w == null ? -1 : w,
                    ((BigDecimal) x.get("valor")).doubleValue()));
        }
        Simulador.aplicar(lotes, aj);
        List<double[]> manual = new ArrayList<>();
        List<Factores.LoteF> lf = new ArrayList<>();
        for (int k = 0; k < series.size(); k++) {
            SerieLote s = series.get(k);
            double[] v = lotes.get(k).valores();
            manual.add(v);
            lf.add(new Factores.LoteF(s.lca(), s.fundo(), s.sector(), s.variedad(), s.anio(), v.clone()));
        }
        List<Factores.Impacto> impactos = Factores.aplicar(semanas, lf, factores);
        return new Calculo(semanas, series, manual, lf.stream().map(l -> l.valores).toList(), impactos);
    }

    // ------------------------------------------------------------------ factores (lectura; la edición está en FactorServicio)

    List<Map<String, Object>> filasFactores(UUID id) {
        return db.filas("""
                SELECT fes_ui_id_factor_escenario AS "id", fes_i_orden AS "orden", fes_v_tipo AS "tipo", fes_v_subtipo AS "subtipo",
                       fes_v_intensidad AS "intensidad", fes_v_nombre AS "nombre", fes_v_descripcion AS "descripcion",
                       fes_js_alcance AS "alcance", fes_d_fecha_desde AS "desde", fes_d_fecha_hasta AS "hasta",
                       fes_de_probabilidad AS "probabilidad", fes_js_parametros AS "parametros", fes_v_origen AS "origen",
                       fes_ui_id_sugerencia_ia AS "sugerenciaId", fes_v_fuente AS "fuente", fes_bo_flg_activo AS "activo",
                       fes_v_usuario_modificacion AS "usuario", fes_dt_fecha_modificacion AS "fecha"
                FROM sch_escenario.tt_fes_factor_escenario
                WHERE fes_ui_id_escenario = ? AND fes_bo_flg_eliminacion = FALSE ORDER BY fes_i_orden
                """, id).stream().map(f -> {
            Map<String, Object> m = new LinkedHashMap<>(f);
            m.put("alcance", mapper.convertValue((JsonNode) f.get("alcance"), Map.class));
            m.put("parametros", mapper.convertValue((JsonNode) f.get("parametros"), Map.class));
            m.put("probabilidad", ((BigDecimal) f.get("probabilidad")).doubleValue());
            m.put("desde", Factores.SIN_FECHA.equals(f.get("desde")) ? null : f.get("desde"));
            m.put("hasta", Factores.SIN_FECHA.equals(f.get("hasta")) ? null : f.get("hasta"));
            return m;
        }).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    @SuppressWarnings("unchecked")
    Factores.Factor aFactor(Map<String, Object> f) {
        Map<String, Object> p = (Map<String, Object>) f.getOrDefault("parametros", Map.of());
        Map<UUID, Double> lotes = new HashMap<>();
        if (p.get("lotes") instanceof Map<?, ?> m) {
            m.forEach((k, v) -> lotes.put(UUID.fromString(k.toString()), ((Number) v).doubleValue()));
        }
        return new Factores.Factor(f.get("id"), (String) f.get("tipo"), Simulador.Filtro.de((Map<String, Object>) f.getOrDefault("alcance", Map.of())),
                (LocalDate) f.get("desde"), (LocalDate) f.get("hasta"), ((Number) f.getOrDefault("probabilidad", 100)).doubleValue(),
                num(p, "volumenPct"), num(p, "dias"), num(p, "capacidadPct"), num(p, "recuperaPct"), (int) num(p, "semanasRecuperacion"), lotes);
    }

    private static double num(Map<String, Object> p, String k) {
        return p.get(k) instanceof Number n ? n.doubleValue() : 0;
    }

    void recalcular(UUID id, Auditor a) {
        Map<String, Object> esc = detalle(id);
        Map<String, Object> cam = campania((UUID) esc.get("campaniaId"));
        Calculo calc = calcular(id, cam, filasFactores(id).stream().filter(f -> Boolean.TRUE.equals(f.get("activo"))).map(this::aFactor).toList());
        List<LocalDate> semanas = calc.semanas();
        List<SerieLote> series = calc.series();
        String etapa = (String) esc.get("etapaBase");
        List<Object[]> upserts = new ArrayList<>();
        for (int k = 0; k < series.size(); k++) {
            SerieLote s = series.get(k);
            double[] v = calc.fin().get(k);
            for (int i = 0; i < semanas.size(); i++) {
                boolean existe = s.original()[i] != 0 || s.cantidad()[i] != 0;
                if (existe || v[i] > 0.00005) {
                    BigDecimal cant = BigDecimal.valueOf(v[i]).setScale(4, RoundingMode.HALF_UP);
                    upserts.add(new Object[]{UuidV7.nuevo(), id, s.lca(), semanas.get(i), etapa, cant, a.usuario(), a.usuario(), a.ip()});
                }
            }
        }
        db.lote("""
                INSERT INTO sch_escenario.tt_pse_proyeccion_semanal
                    (pse_ui_id_proyeccion_semanal, pse_ui_id_escenario, pse_ui_id_lote_campania, pse_d_semana_inicio, pse_v_etapa,
                     pse_de_cantidad_original, pse_de_cantidad, pse_v_usuario_creacion, pse_v_usuario_modificacion, pse_v_ip)
                VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, ?)
                ON CONFLICT (pse_ui_id_escenario, pse_ui_id_lote_campania, pse_d_semana_inicio, pse_v_etapa)
                    WHERE pse_bo_flg_eliminacion = FALSE
                DO UPDATE SET pse_de_cantidad = EXCLUDED.pse_de_cantidad,
                              pse_v_usuario_modificacion = EXCLUDED.pse_v_usuario_modificacion,
                              pse_dt_fecha_modificacion = CURRENT_TIMESTAMP, pse_v_ip = EXCLUDED.pse_v_ip
                """, upserts);
    }

    // ------------------------------------------------------------------ exportación (formato estándar)

    /** Columnas fijas de la plantilla estándar; luego una columna por lunes de semana y al final "total". */
    public static final String[] COLS_ESTANDAR = {"fundo", "sector", "lote", "variedad", "fecha_poda", "fecha_cianamida",
            "fecha_inicio_cosecha", "fecha_fin_cosecha", "etapa", "unidad"};
    private static final int COL_ETAPA = 8;

    /** Columna "total" con la suma de las semanas de cada fila (fórmula de Excel). */
    private static void columnaTotal(Sheet hoja, int col, int primeraSemana, int ultimaSemana, int filas, CellStyle num) {
        hoja.getRow(0).createCell(col).setCellValue("total");
        String a = org.apache.poi.ss.util.CellReference.convertNumToColString(primeraSemana);
        String b = org.apache.poi.ss.util.CellReference.convertNumToColString(ultimaSemana);
        for (int r = 1; r <= filas; r++) {
            Row row = hoja.getRow(r);
            var c = row.createCell(col);
            c.setCellFormula("SUM(" + a + (r + 1) + ":" + b + (r + 1) + ")");
            if (num != null) {
                c.setCellStyle(num);
            }
        }
    }

    public byte[] exportar(UUID id) throws Exception {
        Map<String, Object> esc = detalle(id);
        Map<String, Object> cam = campania((UUID) esc.get("campaniaId"));
        List<LocalDate> semanas = semanasCampania(id, cam);
        Map<UUID, Map<String, LocalDate>> eventos = new HashMap<>();
        for (Map<String, Object> e : db.filas("""
                SELECT efe_ui_id_lote_campania AS "lca", efe_v_tipo AS "tipo", efe_d_fecha AS "fecha"
                FROM sch_escenario.tt_efe_evento_fenologico WHERE efe_ui_id_escenario = ? AND efe_bo_flg_eliminacion = FALSE
                """, id)) {
            eventos.computeIfAbsent((UUID) e.get("lca"), k -> new HashMap<>()).put((String) e.get("tipo"), (LocalDate) e.get("fecha"));
        }
        Map<UUID, String> codLote = new HashMap<>();
        db.filas("""
                SELECT rlc_ui_id_lote_campania AS "id", rlc_v_lote_codigo AS "lote" FROM sch_replica.tm_rlc_lote_campania
                WHERE rlc_ui_id_campania = ?
                """, cam.get("id")).forEach(r -> codLote.put((UUID) r.get("id"), (String) r.get("lote")));
        List<SerieLote> series = series(id, semanas);
        int desde = 0, hasta = semanas.size() - 1;
        TreeSet<Integer> usadas = new TreeSet<>();
        for (SerieLote s : series) {
            for (int i = 0; i < semanas.size(); i++) {
                if (s.cantidad()[i] > 0) {
                    usadas.add(i);
                }
            }
        }
        if (!usadas.isEmpty()) {
            desde = usadas.first();
            hasta = usadas.last();
        }
        Map<String, Double> fac = etapas.factoresDesde((String) cam.get("cultivoCodigo"), (String) esc.get("etapaBase"));
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle fecha = wb.createCellStyle();
            fecha.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
            CellStyle num = wb.createCellStyle();
            num.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("#,##0.00"));
            Sheet p = wb.createSheet("proyeccion");
            Row h = p.createRow(0);
            for (int i = 0; i < COLS_ESTANDAR.length; i++) {
                h.createCell(i).setCellValue(COLS_ESTANDAR[i]);
            }
            for (int i = desde; i <= hasta; i++) {
                var c = h.createCell(COLS_ESTANDAR.length + i - desde);
                c.setCellValue(semanas.get(i));
                c.setCellStyle(fecha);
            }
            int r = 1;
            for (SerieLote s : series) {
                Row row = p.createRow(r++);
                Map<String, LocalDate> ev = eventos.getOrDefault(s.lca(), Map.of());
                row.createCell(0).setCellValue(s.fundo());
                row.createCell(1).setCellValue(s.sector());
                row.createCell(2).setCellValue(codLote.getOrDefault(s.lca(), ""));
                row.createCell(3).setCellValue(s.variedad());
                String[] tipos = {"PODA", "CIANAMIDA", "INICIO_COSECHA", "FIN_COSECHA"};
                for (int t = 0; t < tipos.length; t++) {
                    if (ev.containsKey(tipos[t])) {
                        var c = row.createCell(4 + t);
                        c.setCellValue(ev.get(tipos[t]));
                        c.setCellStyle(fecha);
                    }
                }
                row.createCell(COL_ETAPA).setCellValue((String) esc.get("etapaBase"));
                row.createCell(COL_ETAPA + 1).setCellValue("KG");
                for (int i = desde; i <= hasta; i++) {
                    if (s.cantidad()[i] != 0) {
                        var c = row.createCell(COLS_ESTANDAR.length + i - desde);
                        c.setCellValue(Math.round(s.cantidad()[i] * 100) / 100.0);
                        c.setCellStyle(num);
                    }
                }
            }
            columnaTotal(p, COLS_ESTANDAR.length + hasta - desde + 1, COLS_ESTANDAR.length, COLS_ESTANDAR.length + hasta - desde, series.size(), num);
            p.createFreezePane(4, 1);

            Sheet res = wb.createSheet("resumen_semanal");
            Row rh = res.createRow(0);
            rh.createCell(0).setCellValue("semana_inicio");
            int col = 1;
            for (String e : fac.keySet()) {
                rh.createCell(col++).setCellValue(e.toLowerCase());
            }
            boolean uc = fac.containsKey("KG_EXPORTABLE");
            if (uc) {
                rh.createCell(col).setCellValue("unidades_comerciales (" + cam.get("unidadComercial") + ")");
            }
            double kgUc = ((BigDecimal) cam.get("kgUnidadComercial")).doubleValue();
            for (int i = desde; i <= hasta; i++) {
                Row row = res.createRow(i - desde + 1);
                var c0 = row.createCell(0);
                c0.setCellValue(semanas.get(i));
                c0.setCellStyle(fecha);
                double base = 0;
                for (SerieLote s : series) {
                    base += s.cantidad()[i];
                }
                int cc = 1;
                for (double f : fac.values()) {
                    var c = row.createCell(cc++);
                    c.setCellValue(Math.round(base * f * 100) / 100.0);
                    c.setCellStyle(num);
                }
                if (uc) {
                    var c = row.createCell(cc);
                    c.setCellValue(Math.round(base * fac.get("KG_EXPORTABLE") / kgUc * 100) / 100.0);
                    c.setCellStyle(num);
                }
            }
            Sheet inf = wb.createSheet("escenario");
            String[][] datos = {{"Escenario", (String) esc.get("nombre")}, {"Nombre de origen", (String) esc.get("nombreOrigen")},
                    {"Campaña", cam.get("codigo") + " · " + cam.get("cultivoNombre") + " · " + cam.get("unidadNegocio")},
                    {"Estado", (String) esc.get("estado")}, {"Etapa base", (String) esc.get("etapaBase")},
                    {"Ajustes aplicados", String.valueOf(esc.get("ajustes"))}, {"Exportado", LocalDate.now().toString()},
                    {"Formato", "ESTANDAR_V1: este archivo se puede volver a importar con la plantilla estándar."}};
            for (int i = 0; i < datos.length; i++) {
                Row row = inf.createRow(i);
                row.createCell(0).setCellValue(datos[i][0]);
                row.createCell(1).setCellValue(datos[i][1]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    /** Plantilla estándar vacía, con los lotes de la campaña y sus semanas ya puestos. */
    public byte[] plantillaEstandar(UUID campaniaId, String etapa) throws Exception {
        Map<String, Object> cam = campania(campaniaId);
        String et = etapa == null || etapa.isBlank() ? ("UVA".equals(cam.get("cultivoCodigo")) ? "KG_EXPORTABLE" : "KG_CAMPO") : etapa;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle fecha = wb.createCellStyle();
            fecha.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
            Sheet p = wb.createSheet("proyeccion");
            Row h = p.createRow(0);
            for (int i = 0; i < COLS_ESTANDAR.length; i++) {
                h.createCell(i).setCellValue(COLS_ESTANDAR[i]);
            }
            int c = COLS_ESTANDAR.length;
            for (LocalDate d = Lectura.lunes((LocalDate) cam.get("fechaInicio")); !d.isAfter((LocalDate) cam.get("fechaFin")); d = d.plusWeeks(1)) {
                var cell = h.createCell(c++);
                cell.setCellValue(d);
                cell.setCellStyle(fecha);
            }
            int ultimaSemana = c - 1;
            int r = 1;
            for (Map<String, Object> l : db.filas("""
                    SELECT rlc_v_fundo_nombre AS "fundo", rlc_v_sector_codigo AS "sector", rlc_v_lote_codigo AS "lote",
                           rlc_v_variedad_nombre AS "variedad"
                    FROM sch_replica.tm_rlc_lote_campania
                    WHERE rlc_ui_id_campania = ? AND rlc_bo_flg_eliminacion = FALSE
                    ORDER BY rlc_v_fundo_nombre, rlc_v_sector_codigo, rlc_v_lote_codigo
                    """, campaniaId)) {
                Row row = p.createRow(r++);
                row.createCell(0).setCellValue((String) l.get("fundo"));
                row.createCell(1).setCellValue((String) l.get("sector"));
                row.createCell(2).setCellValue((String) l.get("lote"));
                row.createCell(3).setCellValue((String) l.get("variedad"));
                row.createCell(COL_ETAPA).setCellValue(et);
                row.createCell(COL_ETAPA + 1).setCellValue("KG");
            }
            columnaTotal(p, ultimaSemana + 1, COLS_ESTANDAR.length, ultimaSemana, r - 1, null);
            p.createFreezePane(4, 1);
            Sheet ins = wb.createSheet("instrucciones");
            String[] t = {"Plantilla estándar de proyección (ESTANDAR_V1) para " + cam.get("cultivoNombre") + " " + cam.get("codigo") + ".",
                    "Una fila por lote. Las columnas de semana tienen como encabezado la fecha del lunes.",
                    "Fechas en formato yyyy-mm-dd. fecha_cianamida es propia de uva; déjala vacía en arándano.",
                    "La última columna (total) suma las semanas de la fila; es solo de control y no se importa.",
                    "etapa: KG_CAMPO, KG_PROCESO o KG_EXPORTABLE. unidad: KG o UNIDAD_COMERCIAL (" + cam.get("unidadComercial") + ").",
                    "Todas las filas deben usar la misma etapa y unidad.",
                    "Si no informas fecha_inicio_cosecha ni fecha_fin_cosecha, se calculan desde la primera y la última semana con volumen."};
            for (int i = 0; i < t.length; i++) {
                ins.createRow(i).createCell(0).setCellValue(t[i]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
