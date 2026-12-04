package pe.vanguard.scn.proyecciones.dominio;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.NegocioException;
import pe.vanguard.scn.proyecciones.comun.Textos;
import pe.vanguard.scn.proyecciones.comun.UuidV7;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio.Auditor;
import pe.vanguard.scn.proyecciones.dominio.lectura.Lectores;
import pe.vanguard.scn.proyecciones.dominio.lectura.Lectura;
import pe.vanguard.scn.proyecciones.integracion.Almacenamiento;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Carga de Excel: archivo -> lectura -> resolución contra el maestro -> validación -> staging -> confirmación. */
@ApplicationScoped
public class ImportacionServicio {

    @Inject
    Db db;
    @Inject
    Almacenamiento almacenamiento;
    @Inject
    EscenarioServicio escenarios;
    @Inject
    Etapas etapas;

    // ------------------------------------------------------------------ archivo

    public Map<String, Object> registrarArchivo(Path archivo, String nombre, String mime, Auditor a) throws Exception {
        if (nombre == null || !nombre.toLowerCase().endsWith(".xlsx")) {
            throw NegocioException.invalido("Sube un archivo .xlsx (Excel 2007 o posterior).");
        }
        long tam = Files.size(archivo);
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archivo));
        List<String> hojas = new ArrayList<>();
        try (InputStream in = Files.newInputStream(archivo); Workbook wb = WorkbookFactory.create(in)) {
            wb.forEach(s -> hojas.add(s.getSheetName()));
        } catch (Exception e) {
            throw NegocioException.invalido("No se pudo abrir el Excel: " + e.getMessage());
        }
        UUID id = UuidV7.nuevo();
        String ruta = almacenamiento.guardar(archivo, id, "xlsx");
        db.ejecutar("""
                INSERT INTO sch_importacion.tt_arc_archivo
                    (arc_ui_id_archivo, arc_v_nombre_original, arc_v_proveedor, arc_v_ruta_almacenamiento, arc_c_hash_sha256,
                     arc_bi_tamanio_bytes, arc_v_tipo_mime, arc_v_usuario_creacion, arc_v_usuario_modificacion, arc_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, nombre.length() > 255 ? nombre.substring(0, 255) : nombre, almacenamiento.proveedor(), ruta,
                HexFormat.of().formatHex(hash), tam, mime == null ? "" : mime, a.usuario(), a.usuario(), a.ip());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("archivoId", id);
        out.put("nombre", nombre);
        out.put("tamanioBytes", tam);
        out.put("hojas", hojas);
        return out;
    }

    // ------------------------------------------------------------------ procesar

    public record Solicitud(UUID archivoId, String plantilla, String hoja, UUID campaniaId, String tipo, LocalDate fechaCorte,
                            String nombreOrigen) {
    }

    record LoteRef(UUID id, String fundo, String fundoCodigo, String sector, String sectorCodigo, String lote, UUID variedadId,
                   String variedad) {
    }

    public Map<String, Object> procesar(Solicitud s, Auditor a) throws Exception {
        if (s.archivoId() == null || s.campaniaId() == null || s.plantilla() == null || s.hoja() == null) {
            throw NegocioException.invalido("Indica archivo, campaña, plantilla y hoja.");
        }
        Map<String, Object> cam = escenarios.campania(s.campaniaId());
        String cultivo = (String) cam.get("cultivoCodigo");
        Map<String, Object> pla = db.fila("""
                SELECT pla_ui_id_plantilla_importacion AS "id", pla_v_cultivo_codigo AS "cultivo"
                FROM sch_importacion.tm_pla_plantilla_importacion
                WHERE pla_v_codigo = ? AND pla_bo_flg_eliminacion = FALSE
                """, s.plantilla()).orElseThrow(() -> NegocioException.noEncontrado("La plantilla " + s.plantilla()));
        if (!"TODOS".equals(pla.get("cultivo")) && !cultivo.equals(pla.get("cultivo"))) {
            throw NegocioException.invalido("La plantilla " + s.plantilla() + " es para " + pla.get("cultivo")
                    + " y la campaña es de " + cam.get("cultivoNombre") + ".");
        }
        Map<String, Object> arc = db.fila("""
                SELECT arc_v_ruta_almacenamiento AS "ruta", arc_v_nombre_original AS "nombre" FROM sch_importacion.tt_arc_archivo
                WHERE arc_ui_id_archivo = ? AND arc_bo_flg_eliminacion = FALSE
                """, s.archivoId()).orElseThrow(() -> NegocioException.noEncontrado("El archivo"));

        Lectura.Resultado r;
        try (InputStream in = almacenamiento.abrir((String) arc.get("ruta")); Workbook wb = WorkbookFactory.create(in)) {
            r = Lectores.leer(s.plantilla(), wb, s.hoja());
        }
        if (!r.erroresGenerales.isEmpty()) {
            throw NegocioException.invalido(String.join(" ", r.erroresGenerales));
        }
        if (r.filas.isEmpty()) {
            throw NegocioException.invalido("La hoja '" + s.hoja() + "' no tiene filas con lote.");
        }
        double kgPorUnidad = "UNIDAD_COMERCIAL".equals(r.unidad) ? ((BigDecimal) cam.get("kgUnidadComercial")).doubleValue() : 1.0;

        String nombreOrigen = s.nombreOrigen() == null || s.nombreOrigen().isBlank() ? s.hoja() : s.nombreOrigen();
        UUID esc = escenarios.crear(s.campaniaId(), s.tipo(), s.fechaCorte(), nombreOrigen, r.etapa, a);
        UUID imp = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_importacion.tt_imp_importacion
                    (imp_ui_id_importacion, imp_ui_id_escenario, imp_ui_id_plantilla_importacion, imp_ui_id_archivo, imp_v_hoja,
                     imp_v_usuario_creacion, imp_v_usuario_modificacion, imp_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, imp, esc, pla.get("id"), s.archivoId(), s.hoja(), a.usuario(), a.usuario(), a.ip());

        // Maestro replicado
        Map<String, List<LoteRef>> lotes = new HashMap<>();
        for (Map<String, Object> l : db.filas("""
                SELECT rlc_ui_id_lote_campania AS "id", rlc_v_fundo_nombre AS "fundo", rlc_v_fundo_codigo AS "fundoCodigo",
                       rlc_v_sector_nombre AS "sector", rlc_v_sector_codigo AS "sectorCodigo", rlc_v_lote_codigo AS "lote",
                       rlc_ui_id_variedad AS "variedadId", rlc_v_variedad_nombre AS "variedad",
                       rlc_js_codigos_anteriores AS "anteriores"
                FROM sch_replica.tm_rlc_lote_campania
                WHERE rlc_ui_id_campania = ? AND rlc_bo_flg_eliminacion = FALSE
                """, s.campaniaId())) {
            LoteRef ref = new LoteRef((UUID) l.get("id"), (String) l.get("fundo"), (String) l.get("fundoCodigo"), (String) l.get("sector"),
                    (String) l.get("sectorCodigo"), (String) l.get("lote"), (UUID) l.get("variedadId"), (String) l.get("variedad"));
            lotes.computeIfAbsent(Textos.normalizar(ref.lote()), k -> new ArrayList<>()).add(ref);
            // Códigos anteriores del lote (ej. L01 -> PI01): los Excel antiguos se siguen reconociendo.
            if (l.get("anteriores") instanceof JsonNode ant) {
                ant.forEach(x -> {
                    List<LoteRef> lista = lotes.computeIfAbsent(Textos.normalizar(x.asText()), k -> new ArrayList<>());
                    if (!lista.contains(ref)) {
                        lista.add(ref);
                    }
                });
            }
        }
        if (lotes.isEmpty()) {
            throw NegocioException.invalido("La campaña no tiene lotes en el maestro. Configura el maestro antes de cargar proyecciones.");
        }
        Map<String, UUID> variedades = new HashMap<>();
        Map<UUID, String> nombresVar = new HashMap<>();
        for (Map<String, Object> v : db.filas("""
                SELECT rva_ui_id_variedad AS "id", rva_v_nombre AS "nombre", rva_v_codigo AS "codigo", rva_js_alias AS "alias"
                FROM sch_replica.tm_rva_variedad WHERE rva_v_cultivo_codigo = ? AND rva_bo_flg_eliminacion = FALSE
                """, cultivo)) {
            UUID id = (UUID) v.get("id");
            nombresVar.put(id, (String) v.get("nombre"));
            variedades.put(Textos.normalizar((String) v.get("nombre")), id);
            variedades.put(Textos.normalizar((String) v.get("codigo")), id);
            if (v.get("alias") instanceof JsonNode al) {
                al.forEach(x -> variedades.put(x.asText(), id));
            }
        }

        LocalDate ini = (LocalDate) cam.get("fechaInicio");
        LocalDate fin = (LocalDate) cam.get("fechaFin");
        Set<UUID> usados = new HashSet<>();
        int ok = 0, adv = 0, err = 0;
        List<Object[]> filas = new ArrayList<>();
        for (Lectura.Fila f : r.filas) {
            List<String> msg = new ArrayList<>(f.errores);
            List<String> warn = new ArrayList<>(f.advertencias);
            LoteRef ref = null;
            List<LoteRef> cand = lotes.getOrDefault(Textos.normalizar(f.lote), List.of());
            if (!f.fundo.isEmpty()) {
                String nf = Textos.normalizar(f.fundo);
                cand = cand.stream()
                        .filter(c -> Textos.normalizar(c.fundo()).equals(nf) || Textos.normalizar(c.fundoCodigo()).equals(nf)).toList();
            }
            if (cand.isEmpty()) {
                msg.add("El lote " + f.lote + (f.fundo.isEmpty() ? "" : " del fundo " + f.fundo) + " no existe en el maestro de la campaña.");
            } else if (cand.size() > 1) {
                msg.add("El lote " + f.lote + " existe en más de un fundo; indica el fundo.");
            } else {
                ref = cand.get(0);
                if (!usados.add(ref.id())) {
                    msg.add("El lote " + f.lote + " aparece más de una vez en el Excel.");
                }
                if (!f.sector.isEmpty() && !Textos.normalizar(f.sector).equals(Textos.normalizar(ref.sectorCodigo()))
                        && !Textos.normalizar(f.sector).equals(Textos.normalizar(ref.sector()))) {
                    warn.add("El Excel indica sector " + f.sector + "; en el maestro el lote está en " + ref.sector() + ".");
                }
                if (!f.variedad.isEmpty()) {
                    UUID v = variedades.get(Textos.normalizar(f.variedad));
                    if (v == null) {
                        warn.add("La variedad '" + f.variedad + "' no está en el maestro ni como alias; se usa " + ref.variedad() + " del maestro.");
                    } else if (!v.equals(ref.variedadId())) {
                        warn.add("El Excel dice " + nombresVar.get(v) + "; el maestro tiene " + ref.variedad() + ". Se usa la del maestro.");
                    }
                }
            }
            // volumen a kg de la etapa base
            Map<String, Object> vol = new LinkedHashMap<>();
            double total = 0;
            LocalDate fuera = null;
            for (Map.Entry<LocalDate, BigDecimal> e : f.volumen.entrySet()) {
                double kg = e.getValue().doubleValue() * kgPorUnidad;
                vol.put(e.getKey().toString(), BigDecimal.valueOf(kg).setScale(4, RoundingMode.HALF_UP));
                total += kg;
                if (fuera == null && (e.getKey().isBefore(Lectura.lunes(ini)) || e.getKey().isAfter(fin))) {
                    fuera = e.getKey();
                }
            }
            if (fuera != null) {
                warn.add("Hay volumen fuera de las fechas de la campaña (semana del " + fuera + "). Revisa las fechas de la campaña en el maestro.");
            }
            if (total == 0) {
                warn.add("El lote no tiene volumen proyectado.");
            }
            // eventos: completar inicio y fin de cosecha desde el volumen
            if (!f.volumen.isEmpty()) {
                LocalDate primera = f.volumen.firstKey();
                LocalDate ultima = f.volumen.lastKey().plusDays(6);
                LocalDate ic = f.eventos.get("INICIO_COSECHA");
                if (ic == null) {
                    f.evento("INICIO_COSECHA", primera, "CALCULADO");
                } else if (Math.abs(ChronoUnit.DAYS.between(ic, primera)) > 14) {
                    warn.add("La fecha de cosecha (" + ic + ") no coincide con la primera semana con volumen (" + primera + ").");
                }
                if (!f.eventos.containsKey("FIN_COSECHA")) {
                    f.evento("FIN_COSECHA", ultima, "CALCULADO");
                }
            }
            LocalDate poda = f.eventos.get("PODA");
            LocalDate ic = f.eventos.get("INICIO_COSECHA");
            if (poda != null && ic != null && !ic.isAfter(poda)) {
                warn.add("La cosecha (" + ic + ") no es posterior a la poda (" + poda + ").");
            }
            if (poda == null) {
                warn.add("El lote no tiene fecha de poda.");
            }
            Map<String, Object> ev = new LinkedHashMap<>();
            f.eventos.forEach((t, d) -> ev.put(t, Map.of("fecha", d.toString(), "origen", f.origenEventos.get(t))));
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("eventos", ev);
            datos.put("volumen", vol);
            datos.put("totalKg", BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP));

            String sev = !msg.isEmpty() ? "ERROR" : !warn.isEmpty() ? "ADVERTENCIA" : "OK";
            switch (sev) {
                case "ERROR" -> err++;
                case "ADVERTENCIA" -> adv++;
                default -> ok++;
            }
            List<Map<String, String>> mensajes = new ArrayList<>();
            msg.forEach(m -> mensajes.add(Map.of("nivel", "ERROR", "texto", m)));
            warn.forEach(m -> mensajes.add(Map.of("nivel", "ADVERTENCIA", "texto", m)));
            filas.add(new Object[]{UuidV7.nuevo(), imp, f.filaExcel, corto(f.fundo, 100), corto(f.sector, 100), corto(f.lote, 50),
                    corto(f.variedad, 150), ref == null || "ERROR".equals(sev) ? null : ref.id(), sev, db.json(mensajes).valor(),
                    db.json(datos).valor(), a.usuario(), a.usuario(), a.ip()});
        }
        db.lote("""
                INSERT INTO sch_importacion.tx_ifi_importacion_fila
                    (ifi_ui_id_importacion_fila, ifi_ui_id_importacion, ifi_i_fila_excel, ifi_v_fundo, ifi_v_sector, ifi_v_lote,
                     ifi_v_variedad, ifi_ui_id_lote_campania, ifi_v_severidad, ifi_js_mensajes, ifi_js_datos,
                     ifi_v_usuario_creacion, ifi_v_usuario_modificacion, ifi_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?)
                """, filas);
        long totalLotes = lotes.values().stream().flatMap(List::stream).map(LoteRef::id).distinct().count();
        db.ejecutar("""
                UPDATE sch_importacion.tt_imp_importacion
                SET imp_i_filas_total = ?, imp_i_filas_ok = ?, imp_i_filas_advertencia = ?, imp_i_filas_error = ?,
                    imp_i_lotes_sin_proyeccion = ?, imp_v_usuario_modificacion = ?, imp_dt_fecha_modificacion = CURRENT_TIMESTAMP
                WHERE imp_ui_id_importacion = ?
                """, r.filas.size(), ok, adv, err, (int) Math.max(0, totalLotes - usados.size()), a.usuario(), imp);
        return detalle(imp);
    }

    private static String corto(String s, int n) {
        return s == null ? "" : s.length() > n ? s.substring(0, n) : s;
    }

    // ------------------------------------------------------------------ consulta

    public Map<String, Object> detalle(UUID imp) {
        Map<String, Object> d = db.fila("""
                SELECT imp.imp_ui_id_importacion AS "id", imp.imp_ui_id_escenario AS "escenarioId", imp.imp_v_hoja AS "hoja",
                       imp.imp_v_estado AS "estado", imp.imp_i_filas_total AS "filasTotal", imp.imp_i_filas_ok AS "filasOk",
                       imp.imp_i_filas_advertencia AS "filasAdvertencia", imp.imp_i_filas_error AS "filasError",
                       imp.imp_i_lotes_sin_proyeccion AS "lotesSinProyeccion", pla.pla_v_codigo AS "plantilla",
                       pla.pla_v_nombre AS "plantillaNombre", arc.arc_v_nombre_original AS "archivo",
                       imp.imp_v_usuario_creacion AS "cargadoPor", imp.imp_dt_fecha_creacion AS "cargadoEn"
                FROM sch_importacion.tt_imp_importacion imp
                JOIN sch_importacion.tm_pla_plantilla_importacion pla ON pla.pla_ui_id_plantilla_importacion = imp.imp_ui_id_plantilla_importacion
                JOIN sch_importacion.tt_arc_archivo arc ON arc.arc_ui_id_archivo = imp.imp_ui_id_archivo
                WHERE imp.imp_ui_id_importacion = ?
                """, imp).orElseThrow(() -> NegocioException.noEncontrado("La importación"));
        d.put("escenario", escenarios.detalle((UUID) d.get("escenarioId")));
        d.put("totalKg", db.fila("""
                SELECT COALESCE(SUM((ifi_js_datos ->> 'totalKg')::numeric), 0) AS "t" FROM sch_importacion.tx_ifi_importacion_fila
                WHERE ifi_ui_id_importacion = ? AND ifi_v_severidad <> 'ERROR'
                """, imp).map(x -> x.get("t")).orElse(BigDecimal.ZERO));
        return d;
    }

    public List<Map<String, Object>> filas(UUID imp, String severidad) {
        return db.filas("""
                SELECT ifi_i_fila_excel AS "fila", ifi_v_fundo AS "fundo", ifi_v_sector AS "sector", ifi_v_lote AS "lote",
                       ifi_v_variedad AS "variedad", ifi_v_severidad AS "severidad", ifi_js_mensajes AS "mensajes",
                       ifi_js_datos -> 'eventos' AS "eventos", (ifi_js_datos ->> 'totalKg')::numeric AS "totalKg"
                FROM sch_importacion.tx_ifi_importacion_fila
                WHERE ifi_ui_id_importacion = ? AND (CAST(? AS varchar) IS NULL OR ifi_v_severidad = ?)
                ORDER BY CASE ifi_v_severidad WHEN 'ERROR' THEN 0 WHEN 'ADVERTENCIA' THEN 1 ELSE 2 END, ifi_i_fila_excel
                """, imp, severidad, severidad);
    }

    // ------------------------------------------------------------------ confirmar / descartar

    public Map<String, Object> confirmar(UUID imp, Auditor a) {
        Map<String, Object> d = db.fila("""
                SELECT imp.imp_v_estado AS "estado", imp.imp_ui_id_escenario AS "esc", esc.esc_v_estado AS "estadoEsc",
                       esc.esc_v_etapa_base AS "etapa", imp.imp_i_filas_ok + imp.imp_i_filas_advertencia AS "validas"
                FROM sch_importacion.tt_imp_importacion imp
                JOIN sch_escenario.tt_esc_escenario esc ON esc.esc_ui_id_escenario = imp.imp_ui_id_escenario
                WHERE imp.imp_ui_id_importacion = ?
                FOR UPDATE OF imp
                """, imp).orElseThrow(() -> NegocioException.noEncontrado("La importación"));
        if (!"VALIDADA".equals(d.get("estado")) || !"BORRADOR".equals(d.get("estadoEsc"))) {
            throw NegocioException.invalido("La importación ya fue " + d.get("estado").toString().toLowerCase() + ".");
        }
        if (((Number) d.get("validas")).intValue() == 0) {
            throw NegocioException.invalido("No hay filas válidas para cargar. Corrige el Excel y vuelve a subirlo.");
        }
        UUID esc = (UUID) d.get("esc");
        String etapa = (String) d.get("etapa");
        List<Object[]> eventos = new ArrayList<>();
        List<Object[]> volumen = new ArrayList<>();
        for (Map<String, Object> f : db.filas("""
                SELECT ifi_ui_id_lote_campania AS "lca", ifi_js_datos AS "datos" FROM sch_importacion.tx_ifi_importacion_fila
                WHERE ifi_ui_id_importacion = ? AND ifi_v_severidad <> 'ERROR' AND ifi_ui_id_lote_campania IS NOT NULL
                """, imp)) {
            UUID lca = (UUID) f.get("lca");
            JsonNode datos = (JsonNode) f.get("datos");
            datos.path("eventos").fields().forEachRemaining(e -> eventos.add(new Object[]{UuidV7.nuevo(), esc, lca, e.getKey(),
                    LocalDate.parse(e.getValue().path("fecha").asText()), e.getValue().path("origen").asText(), a.usuario(), a.usuario(), a.ip()}));
            datos.path("volumen").fields().forEachRemaining(e -> {
                BigDecimal kg = e.getValue().decimalValue().setScale(4, RoundingMode.HALF_UP);
                volumen.add(new Object[]{UuidV7.nuevo(), esc, lca, LocalDate.parse(e.getKey()), etapa, kg, kg, a.usuario(), a.usuario(), a.ip()});
            });
        }
        db.lote("""
                INSERT INTO sch_escenario.tt_efe_evento_fenologico
                    (efe_ui_id_evento_fenologico, efe_ui_id_escenario, efe_ui_id_lote_campania, efe_v_tipo, efe_d_fecha, efe_v_origen,
                     efe_v_usuario_creacion, efe_v_usuario_modificacion, efe_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, eventos);
        db.lote("""
                INSERT INTO sch_escenario.tt_pse_proyeccion_semanal
                    (pse_ui_id_proyeccion_semanal, pse_ui_id_escenario, pse_ui_id_lote_campania, pse_d_semana_inicio, pse_v_etapa,
                     pse_de_cantidad_original, pse_de_cantidad, pse_v_usuario_creacion, pse_v_usuario_modificacion, pse_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, volumen);
        db.ejecutar("""
                UPDATE sch_importacion.tt_imp_importacion SET imp_v_estado = 'CONFIRMADA', imp_v_usuario_modificacion = ?,
                       imp_dt_fecha_modificacion = CURRENT_TIMESTAMP, imp_v_ip = ?
                WHERE imp_ui_id_importacion = ?
                """, a.usuario(), a.ip(), imp);
        escenarios.cambiarEstado(esc, "BORRADOR", "VALIDADO", "Importación confirmada: " + volumen.size() + " semanas-lote.", a);
        return detalle(imp);
    }

    public Map<String, Object> descartar(UUID imp, Auditor a) {
        Map<String, Object> d = db.fila("""
                SELECT imp_v_estado AS "estado", imp_ui_id_escenario AS "esc" FROM sch_importacion.tt_imp_importacion
                WHERE imp_ui_id_importacion = ? FOR UPDATE
                """, imp).orElseThrow(() -> NegocioException.noEncontrado("La importación"));
        if (!"VALIDADA".equals(d.get("estado"))) {
            throw NegocioException.invalido("Solo se puede descartar una importación que no fue confirmada.");
        }
        db.ejecutar("""
                UPDATE sch_importacion.tt_imp_importacion SET imp_v_estado = 'DESCARTADA', imp_v_usuario_modificacion = ?,
                       imp_dt_fecha_modificacion = CURRENT_TIMESTAMP, imp_v_ip = ?
                WHERE imp_ui_id_importacion = ?
                """, a.usuario(), a.ip(), imp);
        escenarios.cambiarEstado((UUID) d.get("esc"), "BORRADOR", "ARCHIVADO", "Importación descartada.", a);
        return detalle(imp);
    }
}
