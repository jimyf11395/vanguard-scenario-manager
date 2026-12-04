package pe.vanguard.scn.manoobra.dominio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import pe.vanguard.scn.manoobra.comun.Db;
import pe.vanguard.scn.manoobra.comun.Excel;
import pe.vanguard.scn.manoobra.comun.NegocioException;
import pe.vanguard.scn.manoobra.comun.Textos;
import pe.vanguard.scn.manoobra.comun.UuidV7;
import pe.vanguard.scn.manoobra.dominio.CatalogoServicio.Auditor;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Proyecciones de mano de obra cargadas desde Excel: jornales (o personas) por labor, lote y semana.
 * Las labores de áreas que no usan lote (Packing) se proyectan por labor y, opcionalmente, por fundo.
 * Lectura en dos pasos sin estado: validar (no guarda nada) y guardar (vuelve a leer y valida otra vez).
 */
@ApplicationScoped
public class ProyeccionServicio {

    public static final UUID SIN_LOTE = new UUID(0, 0);
    public static final String[] COLS = {"area", "labor_codigo", "labor", "fundo", "sector", "lote", "unidad"};
    private static final List<String> UNIDADES = List.of("JORNALES", "PERSONAS");

    @Inject
    Db db;
    @Inject
    CatalogoServicio catalogo;

    static LocalDate lunes(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public Map<String, Object> campania(UUID id) {
        if (id == null) {
            throw NegocioException.invalido("Elige la campaña.");
        }
        return db.fila("""
                SELECT rcp_ui_id_campania AS "id", rcp_v_codigo AS "codigo", rcp_v_nombre AS "nombre", rcp_v_cultivo_codigo AS "cultivoCodigo",
                       rcp_v_cultivo_nombre AS "cultivoNombre", rcp_d_fecha_inicio AS "fechaInicio", rcp_d_fecha_fin AS "fechaFin",
                       rcp_v_etiqueta_sector AS "etiquetaSector"
                FROM sch_replica.tm_rcp_campania WHERE rcp_ui_id_campania = ? AND rcp_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("La campaña"));
    }

    private List<Map<String, Object>> labores() {
        return db.filas("""
                SELECT l.lab_ui_id_labor AS "id", l.lab_v_codigo AS "codigo", l.lab_v_nombre AS "nombre", a.are_v_nombre AS "area",
                       a.are_bo_flg_usa_lote AS "usaLote", l.lab_v_unidad_rendimiento AS "unidad"
                FROM sch_catalogo.tm_lab_labor l JOIN sch_catalogo.tm_are_area_labor a ON a.are_ui_id_area_labor = l.lab_ui_id_area_labor
                WHERE l.lab_bo_flg_eliminacion = FALSE AND a.are_bo_flg_eliminacion = FALSE
                ORDER BY a.are_bo_flg_usa_lote DESC, a.are_v_nombre, l.lab_v_codigo
                """);
    }

    private List<Map<String, Object>> lotes(UUID campania) {
        return db.filas("""
                SELECT rlc_ui_id_lote_campania AS "id", rlc_v_fundo_codigo AS "fundoCodigo", rlc_v_fundo_nombre AS "fundo",
                       rlc_v_sector_codigo AS "sector", rlc_v_lote_codigo AS "lote", rlc_js_codigos_anteriores AS "anteriores"
                FROM sch_replica.tm_rlc_lote_campania WHERE rlc_ui_id_campania = ? AND rlc_bo_flg_eliminacion = FALSE
                ORDER BY rlc_v_fundo_nombre, rlc_v_sector_codigo, rlc_v_lote_codigo
                """, campania);
    }

    // ------------------------------------------------------------------ plantilla

    /** Plantilla con una fila por labor de campo y lote, una fila por labor de packing, y una columna por lunes de la campaña. */
    public byte[] plantilla(UUID campaniaId) throws Exception {
        Map<String, Object> cam = campania(campaniaId);
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle fecha = wb.createCellStyle();
            fecha.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
            Sheet p = wb.createSheet("proyeccion");
            Row h = p.createRow(0);
            for (int i = 0; i < COLS.length; i++) {
                h.createCell(i).setCellValue(COLS[i]);
            }
            int c = COLS.length;
            for (LocalDate d = lunes((LocalDate) cam.get("fechaInicio")); !d.isAfter((LocalDate) cam.get("fechaFin")); d = d.plusWeeks(1)) {
                Cell cell = h.createCell(c++);
                cell.setCellValue(d);
                cell.setCellStyle(fecha);
            }
            int ultima = c - 1;
            int r = 1;
            List<Map<String, Object>> lts = lotes(campaniaId);
            for (Map<String, Object> l : labores()) {
                if (Boolean.TRUE.equals(l.get("usaLote"))) {
                    for (Map<String, Object> lt : lts) {
                        Row row = p.createRow(r++);
                        fila(row, l, (String) lt.get("fundo"), (String) lt.get("sector"), (String) lt.get("lote"));
                    }
                } else {
                    fila(p.createRow(r++), l, "", "", "");
                }
            }
            String a = CellReference.convertNumToColString(COLS.length);
            String b = CellReference.convertNumToColString(ultima);
            h.createCell(ultima + 1).setCellValue("total");
            for (int i = 1; i < r; i++) {
                p.getRow(i).createCell(ultima + 1).setCellFormula("SUM(" + a + (i + 1) + ":" + b + (i + 1) + ")");
            }
            p.createFreezePane(COLS.length, 1);
            p.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(r - 1, 1), 0, COLS.length - 1));
            Sheet lab = wb.createSheet("labores");
            Row lh = lab.createRow(0);
            String[] t0 = {"area", "labor_codigo", "labor", "se_asigna_a", "unidad_de_avance"};
            for (int i = 0; i < t0.length; i++) {
                lh.createCell(i).setCellValue(t0[i]);
            }
            int k = 1;
            for (Map<String, Object> l : labores()) {
                Row row = lab.createRow(k++);
                row.createCell(0).setCellValue((String) l.get("area"));
                row.createCell(1).setCellValue((String) l.get("codigo"));
                row.createCell(2).setCellValue((String) l.get("nombre"));
                row.createCell(3).setCellValue(Boolean.TRUE.equals(l.get("usaLote")) ? "Lote" : "Planta (sin lote)");
                row.createCell(4).setCellValue((String) l.get("unidad"));
            }
            Sheet ins = wb.createSheet("instrucciones");
            String[] t = {"Plantilla de proyección de mano de obra para " + cam.get("cultivoNombre") + " " + cam.get("codigo") + ".",
                    "Una fila por labor y lote (campo) o por labor (packing). Las columnas de semana tienen como encabezado la fecha del lunes.",
                    "labor_codigo manda: se usa para reconocer la labor (POD, RAL, COS...). Si está vacío se busca por el nombre de la labor.",
                    "Las labores de packing no llevan lote. El fundo es opcional (úsalo si la planta está en un fundo).",
                    "unidad: JORNALES o PERSONAS. Todas las filas deben usar la misma unidad.",
                    "Puedes borrar las filas que no proyectes. Las filas sin cantidades se ignoran.",
                    "La última columna (total) suma las semanas de la fila; es solo de control y no se importa."};
            for (int i = 0; i < t.length; i++) {
                ins.createRow(i).createCell(0).setCellValue(t[i]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void fila(Row row, Map<String, Object> l, String fundo, String sector, String lote) {
        row.createCell(0).setCellValue((String) l.get("area"));
        row.createCell(1).setCellValue((String) l.get("codigo"));
        row.createCell(2).setCellValue((String) l.get("nombre"));
        row.createCell(3).setCellValue(fundo);
        row.createCell(4).setCellValue(sector);
        row.createCell(5).setCellValue(lote);
        row.createCell(6).setCellValue("JORNALES");
    }

    // ------------------------------------------------------------------ lectura y validación

    public record Mensaje(int fila, String nivel, String texto) {
    }

    record Linea(int fila, UUID labor, UUID lote, String fundo, TreeMap<LocalDate, BigDecimal> semanas) {
    }

    public static final class Lectura {
        public final List<Linea> lineas = new ArrayList<>();
        public final List<Mensaje> mensajes = new ArrayList<>();
        public String unidad;
        public String hoja;
        int filasLeidas;

        boolean conErrores() {
            return mensajes.stream().anyMatch(m -> "ERROR".equals(m.nivel()));
        }
    }

    public Lectura leer(Path archivo, String hojaPedida, UUID campaniaId) throws Exception {
        Map<String, Object> cam = campania(campaniaId);
        LocalDate ini = lunes((LocalDate) cam.get("fechaInicio"));
        LocalDate fin = (LocalDate) cam.get("fechaFin");
        Map<String, Map<String, Object>> labPorCodigo = new HashMap<>();
        Map<String, Map<String, Object>> labPorNombre = new HashMap<>();
        for (Map<String, Object> l : labores()) {
            labPorCodigo.put(Textos.normalizar((String) l.get("codigo")), l);
            labPorNombre.put(Textos.normalizar((String) l.get("nombre")), l);
        }
        // lote por "fundo|lote" (fundo por código o nombre) y por lote solo cuando el código no se repite
        Map<String, List<Map<String, Object>>> lotePorClave = new HashMap<>();
        Map<String, String> fundoCodigo = new HashMap<>();
        for (Map<String, Object> l : lotes(campaniaId)) {
            List<String> cods = new ArrayList<>();
            cods.add((String) l.get("lote"));
            if (l.get("anteriores") instanceof com.fasterxml.jackson.databind.JsonNode n) {
                n.forEach(x -> cods.add(x.asText()));
            }
            String fc = Textos.normalizar((String) l.get("fundoCodigo"));
            String fn = Textos.normalizar((String) l.get("fundo"));
            fundoCodigo.put(fc, (String) l.get("fundoCodigo"));
            fundoCodigo.put(fn, (String) l.get("fundoCodigo"));
            for (String cod : cods) {
                String lc = Textos.normalizar(cod);
                for (String k : List.of(fc + "|" + lc, fn + "|" + lc, "*|" + lc)) {
                    List<Map<String, Object>> lista = lotePorClave.computeIfAbsent(k, x -> new ArrayList<>());
                    if (!lista.contains(l)) {
                        lista.add(l);
                    }
                }
            }
        }

        Lectura r = new Lectura();
        try (InputStream in = Files.newInputStream(archivo); Workbook wb = WorkbookFactory.create(in)) {
            Sheet s = hojaPedida != null && !hojaPedida.isBlank() ? wb.getSheet(hojaPedida) : wb.getSheet("proyeccion");
            if (s == null) {
                s = wb.getSheetAt(0);
            }
            r.hoja = s.getSheetName();
            Map<String, Integer> h = Excel.encabezados(s, 0);
            if (!h.containsKey("laborcodigo") && !h.containsKey("labor")) {
                r.mensajes.add(new Mensaje(1, "ERROR", "Falta la columna 'labor_codigo' o 'labor' en la fila 1 de la hoja " + r.hoja + "."));
                return r;
            }
            Map<Integer, LocalDate> sem = new LinkedHashMap<>();
            Row hdr = s.getRow(0);
            for (Cell c : hdr) {
                if ("total".equals(Textos.normalizar(Excel.texto(hdr, c.getColumnIndex())))) {
                    break;
                }
                LocalDate d = Excel.fecha(hdr, c.getColumnIndex());
                if (d != null) {
                    sem.put(c.getColumnIndex(), lunes(d));
                }
            }
            if (sem.isEmpty()) {
                r.mensajes.add(new Mensaje(1, "ERROR", "No hay columnas de semana: el encabezado de cada semana debe ser la fecha del lunes."));
                return r;
            }
            int fueraDeCampania = 0;
            Map<String, Integer> vistos = new HashMap<>();
            for (int i = 1; i <= s.getLastRowNum(); i++) {
                Row row = s.getRow(i);
                if (row == null) {
                    continue;
                }
                int nFila = i + 1;
                String cod = Excel.texto(row, h.get("laborcodigo"));
                String nom = Excel.texto(row, h.get("labor"));
                if (cod.isEmpty() && nom.isEmpty()) {
                    continue;
                }
                TreeMap<LocalDate, BigDecimal> valores = new TreeMap<>();
                boolean negativo = false;
                for (Map.Entry<Integer, LocalDate> e : sem.entrySet()) {
                    BigDecimal v = Excel.numero(row, e.getKey());
                    if (v == null || v.signum() == 0) {
                        continue;
                    }
                    if (v.signum() < 0) {
                        negativo = true;
                        continue;
                    }
                    valores.merge(e.getValue(), v, BigDecimal::add);
                }
                if (valores.isEmpty() && !negativo) {
                    continue;
                }
                r.filasLeidas++;
                if (negativo) {
                    r.mensajes.add(new Mensaje(nFila, "ERROR", "Hay cantidades negativas."));
                }
                Map<String, Object> lab = !cod.isEmpty() ? labPorCodigo.get(Textos.normalizar(cod)) : labPorNombre.get(Textos.normalizar(nom));
                if (lab == null && !cod.isEmpty() && !nom.isEmpty()) {
                    lab = labPorNombre.get(Textos.normalizar(nom));
                }
                if (lab == null) {
                    r.mensajes.add(new Mensaje(nFila, "ERROR", "La labor '" + (cod.isEmpty() ? nom : cod) + "' no está en el catálogo de labores."));
                    continue;
                }
                String unidad = Excel.texto(row, h.get("unidad")).toUpperCase();
                if (unidad.isEmpty()) {
                    unidad = "JORNALES";
                }
                if (!UNIDADES.contains(unidad)) {
                    r.mensajes.add(new Mensaje(nFila, "ERROR", "La unidad '" + unidad + "' no es válida. Usa JORNALES o PERSONAS."));
                } else if (r.unidad == null) {
                    r.unidad = unidad;
                } else if (!r.unidad.equals(unidad)) {
                    r.mensajes.add(new Mensaje(nFila, "ERROR", "Todas las filas deben usar la misma unidad (" + r.unidad + ")."));
                }
                String fundoTxt = Textos.limpio(Excel.texto(row, h.get("fundo")));
                String loteTxt = Textos.limpio(Excel.texto(row, h.get("lote")));
                UUID lote = SIN_LOTE;
                String fundo = "";
                if (Boolean.TRUE.equals(lab.get("usaLote"))) {
                    if (loteTxt.isEmpty()) {
                        r.mensajes.add(new Mensaje(nFila, "ERROR", "La labor " + lab.get("nombre") + " se proyecta por lote: indica el lote."));
                        continue;
                    }
                    String clave = (fundoTxt.isEmpty() ? "*" : Textos.normalizar(fundoTxt)) + "|" + Textos.normalizar(loteTxt);
                    List<Map<String, Object>> c = lotePorClave.getOrDefault(clave, List.of());
                    if (c.isEmpty()) {
                        r.mensajes.add(new Mensaje(nFila, "ERROR", "El lote " + (fundoTxt.isEmpty() ? "" : fundoTxt + " / ") + loteTxt
                                + " no está en la campaña " + cam.get("codigo") + " del maestro agrícola."));
                        continue;
                    }
                    if (c.size() > 1) {
                        r.mensajes.add(new Mensaje(nFila, "ERROR", "El lote " + loteTxt + " existe en varios fundos: indica el fundo."));
                        continue;
                    }
                    lote = (UUID) c.get(0).get("id");
                    fundo = (String) c.get(0).get("fundoCodigo");
                } else {
                    if (!loteTxt.isEmpty()) {
                        r.mensajes.add(new Mensaje(nFila, "ADVERTENCIA", "La labor " + lab.get("nombre") + " no se asigna a lote; se ignora el lote " + loteTxt + "."));
                    }
                    if (!fundoTxt.isEmpty()) {
                        fundo = fundoCodigo.get(Textos.normalizar(fundoTxt));
                        if (fundo == null) {
                            r.mensajes.add(new Mensaje(nFila, "ERROR", "El fundo '" + fundoTxt + "' no está en la campaña."));
                            continue;
                        }
                    }
                }
                for (LocalDate d : valores.keySet()) {
                    if (d.isBefore(ini) || d.isAfter(fin)) {
                        fueraDeCampania++;
                        break;
                    }
                }
                String clave = lab.get("id") + "|" + lote + "|" + fundo;
                Integer previa = vistos.get(clave);
                if (previa != null) {
                    r.mensajes.add(new Mensaje(nFila, "ADVERTENCIA", "Repite la labor y el lote de la fila " + previa + "; se suman."));
                    for (Linea ln : r.lineas) {
                        if (ln.labor().equals(lab.get("id")) && ln.lote().equals(lote) && ln.fundo().equals(fundo)) {
                            valores.forEach((k, v) -> ln.semanas().merge(k, v, BigDecimal::add));
                        }
                    }
                    continue;
                }
                vistos.put(clave, nFila);
                r.lineas.add(new Linea(nFila, (UUID) lab.get("id"), lote, fundo, valores));
            }
            if (fueraDeCampania > 0) {
                r.mensajes.add(new Mensaje(0, "ADVERTENCIA", fueraDeCampania + " filas tienen semanas fuera de la campaña (" + ini + " a " + fin + "). Se guardan igual."));
            }
            if (r.lineas.isEmpty() && !r.conErrores()) {
                r.mensajes.add(new Mensaje(0, "ERROR", "El archivo no tiene cantidades: completa al menos una semana."));
            }
        }
        if (r.unidad == null) {
            r.unidad = "JORNALES";
        }
        return r;
    }

    /** Resumen para la pantalla de revisión: totales por labor y semana, y los mensajes por fila. */
    public Map<String, Object> resumen(Lectura r) {
        Map<UUID, Map<String, Object>> labs = new HashMap<>();
        labores().forEach(l -> labs.put((UUID) l.get("id"), l));
        TreeSet<LocalDate> semanas = new TreeSet<>();
        r.lineas.forEach(l -> semanas.addAll(l.semanas().keySet()));
        List<LocalDate> sem = new ArrayList<>(semanas);
        Map<UUID, double[]> porLabor = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        int lotes = (int) r.lineas.stream().map(Linea::lote).filter(x -> !SIN_LOTE.equals(x)).distinct().count();
        for (Linea l : r.lineas) {
            double[] v = porLabor.computeIfAbsent(l.labor(), x -> new double[sem.size()]);
            for (Map.Entry<LocalDate, BigDecimal> e : l.semanas().entrySet()) {
                v[sem.indexOf(e.getKey())] += e.getValue().doubleValue();
                total = total.add(e.getValue());
            }
        }
        List<Map<String, Object>> series = new ArrayList<>();
        porLabor.forEach((id, v) -> {
            Map<String, Object> l = labs.get(id);
            series.add(Map.of("laborId", id, "codigo", l.get("codigo"), "labor", l.get("nombre"), "area", l.get("area"), "valores", v));
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("hoja", r.hoja);
        out.put("unidad", r.unidad);
        out.put("filas", r.filasLeidas);
        out.put("filasValidas", r.lineas.size());
        out.put("lotes", lotes);
        out.put("errores", r.mensajes.stream().filter(m -> "ERROR".equals(m.nivel())).count());
        out.put("advertencias", r.mensajes.stream().filter(m -> "ADVERTENCIA".equals(m.nivel())).count());
        out.put("total", total.setScale(2, RoundingMode.HALF_UP));
        out.put("semanas", sem.stream().map(LocalDate::toString).toList());
        out.put("series", series);
        out.put("mensajes", r.mensajes.stream().limit(500).toList());
        return out;
    }

    // ------------------------------------------------------------------ guardar y estados

    public record Cabecera(UUID campaniaId, String tipo, LocalDate fechaCorte, String nombreOrigen, String archivoNombre) {
    }

    public UUID guardar(Lectura r, Cabecera c, Auditor a) {
        if (r.conErrores()) {
            throw NegocioException.invalido("El archivo tiene errores. Corrígelos y vuelve a validarlo antes de guardar.");
        }
        String tipo = c.tipo() == null ? "FORECAST" : c.tipo().toUpperCase();
        if (!List.of("FORECAST", "PRESUPUESTO").contains(tipo)) {
            throw NegocioException.invalido("El tipo debe ser FORECAST o PRESUPUESTO.");
        }
        LocalDate corte = c.fechaCorte() == null ? LocalDate.now() : c.fechaCorte();
        Map<String, Object> cam = campania(c.campaniaId());
        int version = ((Number) db.fila("""
                SELECT COALESCE(MAX(pmo_i_version), 0) + 1 AS "v" FROM sch_proyeccion.tt_pmo_proyeccion_mano_obra
                WHERE pmo_ui_id_campania = ? AND pmo_v_tipo = ? AND pmo_d_fecha_corte = ? AND pmo_bo_flg_eliminacion = FALSE
                """, c.campaniaId(), tipo, corte).orElseThrow().get("v")).intValue();
        String nombre = ("PRESUPUESTO".equals(tipo) ? "PPTO " : "FC ") + corte.toString().substring(0, 7) + " v" + version;
        String origen = Textos.limpio(c.nombreOrigen());
        String archivo = Textos.limpio(c.archivoNombre());
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_proyeccion.tt_pmo_proyeccion_mano_obra
                    (pmo_ui_id_proyeccion_mano_obra, pmo_ui_id_campania, pmo_v_tipo, pmo_d_fecha_corte, pmo_i_version, pmo_v_nombre,
                     pmo_v_nombre_origen, pmo_v_unidad, pmo_v_archivo_nombre, pmo_v_hoja, pmo_v_usuario_creacion, pmo_v_usuario_modificacion, pmo_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, c.campaniaId(), tipo, corte, version, nombre, corta(origen, 150), r.unidad, corta(archivo, 255), corta(r.hoja, 100),
                a.usuario(), a.usuario(), a.ip());
        List<Object[]> filas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Linea l : r.lineas) {
            for (Map.Entry<LocalDate, BigDecimal> e : l.semanas().entrySet()) {
                filas.add(new Object[]{UuidV7.nuevo(), id, l.labor(), l.lote(), l.fundo(), e.getKey(), e.getValue().setScale(4, RoundingMode.HALF_UP),
                        l.fila(), a.usuario(), a.usuario(), a.ip()});
                total = total.add(e.getValue());
            }
        }
        db.lote("""
                INSERT INTO sch_proyeccion.tt_dmo_detalle_mano_obra
                    (dmo_ui_id_detalle_mano_obra, dmo_ui_id_proyeccion_mano_obra, dmo_ui_id_labor, dmo_ui_id_lote_campania, dmo_v_fundo_codigo,
                     dmo_d_semana_inicio, dmo_de_cantidad, dmo_i_fila_excel, dmo_v_usuario_creacion, dmo_v_usuario_modificacion, dmo_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, filas);
        Map<String, Object> despues = new LinkedHashMap<>();
        despues.put("campania", cam.get("cultivoNombre") + " " + cam.get("codigo"));
        despues.put("nombre", nombre);
        despues.put("nombreOrigen", origen);
        despues.put("archivo", archivo);
        despues.put("unidad", r.unidad);
        despues.put("filas", String.valueOf(r.lineas.size()));
        despues.put("total", total.setScale(2, RoundingMode.HALF_UP).toPlainString());
        catalogo.registrar("PROYECCION", id, "CREAR", "CARGA_MASIVA", "Proyección " + nombre + " (" + cam.get("cultivoNombre") + " " + cam.get("codigo") + ")",
                Map.of(), despues, a);
        return id;
    }

    private static String corta(String s, int n) {
        return s == null ? "" : s.length() > n ? s.substring(0, n) : s;
    }

    public void cambiarEstado(UUID id, String estado, String comentario, Auditor a) {
        String e = estado == null ? "" : estado.toUpperCase();
        if (!List.of("BORRADOR", "PUBLICADO", "ARCHIVADO").contains(e)) {
            throw NegocioException.invalido("Estado no válido.");
        }
        Map<String, Object> p = db.fila("""
                SELECT pmo_v_estado AS "estado", pmo_v_nombre AS "nombre", pmo_ui_id_campania AS "campania", pmo_v_tipo AS "tipo"
                FROM sch_proyeccion.tt_pmo_proyeccion_mano_obra WHERE pmo_ui_id_proyeccion_mano_obra = ? AND pmo_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("La proyección"));
        String antes = (String) p.get("estado");
        if (antes.equals(e)) {
            return;
        }
        if ("ARCHIVADO".equals(antes) && "PUBLICADO".equals(e)) {
            throw NegocioException.invalido("Una proyección archivada no se puede publicar. Vuelve a cargarla.");
        }
        String com = corta(Textos.limpio(comentario), 500);
        if ("PUBLICADO".equals(e)) {
            // solo una proyección publicada por campaña y tipo: la anterior se archiva
            for (Map<String, Object> o : db.filas("""
                    SELECT pmo_ui_id_proyeccion_mano_obra AS "id", pmo_v_nombre AS "nombre" FROM sch_proyeccion.tt_pmo_proyeccion_mano_obra
                    WHERE pmo_ui_id_campania = ? AND pmo_v_tipo = ? AND pmo_v_estado = 'PUBLICADO' AND pmo_ui_id_proyeccion_mano_obra <> ?
                      AND pmo_bo_flg_eliminacion = FALSE
                    """, p.get("campania"), p.get("tipo"), id)) {
                actualizarEstado((UUID) o.get("id"), "PUBLICADO", "ARCHIVADO", "Reemplazada por " + p.get("nombre"), (String) o.get("nombre"), a);
            }
        }
        actualizarEstado(id, antes, e, com, (String) p.get("nombre"), a);
    }

    private void actualizarEstado(UUID id, String antes, String despues, String comentario, String nombre, Auditor a) {
        db.ejecutar("""
                UPDATE sch_proyeccion.tt_pmo_proyeccion_mano_obra SET pmo_v_estado = ?, pmo_v_comentario = ?, pmo_v_usuario_modificacion = ?,
                       pmo_dt_fecha_modificacion = CURRENT_TIMESTAMP, pmo_v_ip = ?
                WHERE pmo_ui_id_proyeccion_mano_obra = ?
                """, despues, comentario, a.usuario(), a.ip(), id);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("estado", despues);
        d.put("comentario", comentario);
        Map<String, Object> an = new LinkedHashMap<>();
        an.put("estado", antes);
        an.put("comentario", "");
        catalogo.registrar("PROYECCION", id, "MODIFICAR", "API", "Proyección " + nombre, an, d, a);
    }

    // ------------------------------------------------------------------ consulta

    private static final String SELECT_CABECERA = """
            SELECT pmo.pmo_ui_id_proyeccion_mano_obra AS "id", pmo.pmo_ui_id_campania AS "campaniaId", rcp.rcp_v_codigo AS "campaniaCodigo",
                   rcp.rcp_v_cultivo_codigo AS "cultivoCodigo", rcp.rcp_v_cultivo_nombre AS "cultivoNombre",
                   pmo.pmo_v_tipo AS "tipo", pmo.pmo_d_fecha_corte AS "fechaCorte", pmo.pmo_i_version AS "version", pmo.pmo_v_nombre AS "nombre",
                   pmo.pmo_v_nombre_origen AS "nombreOrigen", pmo.pmo_v_estado AS "estado", pmo.pmo_v_unidad AS "unidad",
                   pmo.pmo_v_archivo_nombre AS "archivo", pmo.pmo_v_hoja AS "hoja", pmo.pmo_v_comentario AS "comentario",
                   pmo.pmo_v_usuario_creacion AS "creadoPor", pmo.pmo_dt_fecha_creacion AS "creadoEn",
                   pmo.pmo_v_usuario_modificacion AS "modificadoPor", pmo.pmo_dt_fecha_modificacion AS "modificadoEn",
                   COALESCE(t.total, 0) AS "total", COALESCE(t.lotes, 0) AS "lotes", COALESCE(t.labores, 0) AS "labores",
                   t.desde AS "desde", t.hasta AS "hasta"
            FROM sch_proyeccion.tt_pmo_proyeccion_mano_obra pmo
            JOIN sch_replica.tm_rcp_campania rcp ON rcp.rcp_ui_id_campania = pmo.pmo_ui_id_campania
            LEFT JOIN LATERAL (
                SELECT SUM(dmo_de_cantidad) AS total, COUNT(DISTINCT NULLIF(dmo_ui_id_lote_campania, '00000000-0000-0000-0000-000000000000')) AS lotes,
                       COUNT(DISTINCT dmo_ui_id_labor) AS labores, MIN(dmo_d_semana_inicio) AS desde, MAX(dmo_d_semana_inicio) AS hasta
                FROM sch_proyeccion.tt_dmo_detalle_mano_obra
                WHERE dmo_ui_id_proyeccion_mano_obra = pmo.pmo_ui_id_proyeccion_mano_obra AND dmo_bo_flg_eliminacion = FALSE) t ON TRUE
            """;

    public List<Map<String, Object>> listar(UUID campania) {
        return db.filas(SELECT_CABECERA + """
                WHERE pmo.pmo_bo_flg_eliminacion = FALSE AND (CAST(? AS uuid) IS NULL OR pmo.pmo_ui_id_campania = ?)
                ORDER BY pmo.pmo_dt_fecha_creacion DESC
                """, campania, campania);
    }

    /** Detalle: serie semanal por labor y tabla por labor y fundo (o lote si se pide). */
    public Map<String, Object> detalle(UUID id) {
        Map<String, Object> cab = db.fila(SELECT_CABECERA + " WHERE pmo.pmo_ui_id_proyeccion_mano_obra = ? AND pmo.pmo_bo_flg_eliminacion = FALSE", id)
                .orElseThrow(() -> NegocioException.noEncontrado("La proyección"));
        Map<String, Object> cam = campania((UUID) cab.get("campaniaId"));
        List<LocalDate> semanas = new ArrayList<>();
        LocalDate desde = lunes((LocalDate) cam.get("fechaInicio"));
        LocalDate hasta = (LocalDate) cam.get("fechaFin");
        if (cab.get("desde") instanceof LocalDate d && d.isBefore(desde)) {
            desde = d;
        }
        if (cab.get("hasta") instanceof LocalDate d && d.isAfter(hasta)) {
            hasta = d;
        }
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusWeeks(1)) {
            semanas.add(d);
        }
        Map<LocalDate, Integer> idx = new HashMap<>();
        for (int i = 0; i < semanas.size(); i++) {
            idx.put(semanas.get(i), i);
        }
        List<Map<String, Object>> filas = db.filas("""
                SELECT dmo.dmo_ui_id_labor AS "laborId", lab.lab_v_codigo AS "codigo", lab.lab_v_nombre AS "labor", are.are_v_nombre AS "area",
                       are.are_bo_flg_usa_lote AS "usaLote", lab.lab_v_unidad_rendimiento AS "unidadAvance",
                       dmo.dmo_ui_id_lote_campania AS "loteId", COALESCE(rlc.rlc_v_fundo_codigo, dmo.dmo_v_fundo_codigo) AS "fundoCodigo",
                       COALESCE(rlc.rlc_v_fundo_nombre, '') AS "fundo", COALESCE(rlc.rlc_v_sector_codigo, '') AS "sector",
                       COALESCE(rlc.rlc_v_lote_codigo, '') AS "lote", COALESCE(rlc.rlc_de_area_ha, 0) AS "ha",
                       dmo.dmo_d_semana_inicio AS "semana", dmo.dmo_de_cantidad AS "cantidad"
                FROM sch_proyeccion.tt_dmo_detalle_mano_obra dmo
                JOIN sch_catalogo.tm_lab_labor lab ON lab.lab_ui_id_labor = dmo.dmo_ui_id_labor
                JOIN sch_catalogo.tm_are_area_labor are ON are.are_ui_id_area_labor = lab.lab_ui_id_area_labor
                LEFT JOIN sch_replica.tm_rlc_lote_campania rlc ON rlc.rlc_ui_id_lote_campania = dmo.dmo_ui_id_lote_campania
                WHERE dmo.dmo_ui_id_proyeccion_mano_obra = ? AND dmo.dmo_bo_flg_eliminacion = FALSE
                ORDER BY are.are_bo_flg_usa_lote DESC, lab.lab_v_codigo, rlc.rlc_v_fundo_nombre, rlc.rlc_v_lote_codigo
                """, id);
        Map<String, Map<String, Object>> porLote = new LinkedHashMap<>();
        for (Map<String, Object> f : filas) {
            String k = f.get("laborId") + "|" + f.get("loteId") + "|" + f.get("fundoCodigo");
            Map<String, Object> g = porLote.computeIfAbsent(k, x -> {
                Map<String, Object> n = new LinkedHashMap<>();
                for (String c : List.of("laborId", "codigo", "labor", "area", "usaLote", "unidadAvance", "fundoCodigo", "fundo", "sector", "lote", "ha")) {
                    n.put(c, f.get(c));
                }
                n.put("valores", new double[semanas.size()]);
                return n;
            });
            Integer i = idx.get((LocalDate) f.get("semana"));
            if (i != null) {
                ((double[]) g.get("valores"))[i] += ((BigDecimal) f.get("cantidad")).doubleValue();
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("proyeccion", cab);
        out.put("campania", cam);
        out.put("semanas", semanas.stream().map(LocalDate::toString).toList());
        out.put("filas", new ArrayList<>(porLote.values()));
        return out;
    }

    /** Exporta la proyección guardada con el mismo formato de la plantilla, para corregirla y volver a cargarla. */
    public byte[] exportar(UUID id) throws Exception {
        Map<String, Object> d = detalle(id);
        @SuppressWarnings("unchecked") List<String> semanas = (List<String>) d.get("semanas");
        @SuppressWarnings("unchecked") List<Map<String, Object>> filas = (List<Map<String, Object>>) d.get("filas");
        @SuppressWarnings("unchecked") Map<String, Object> cab = (Map<String, Object>) d.get("proyeccion");
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle fecha = wb.createCellStyle();
            fecha.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
            Sheet p = wb.createSheet("proyeccion");
            Row h = p.createRow(0);
            for (int i = 0; i < COLS.length; i++) {
                h.createCell(i).setCellValue(COLS[i]);
            }
            for (int i = 0; i < semanas.size(); i++) {
                Cell c = h.createCell(COLS.length + i);
                c.setCellValue(LocalDate.parse(semanas.get(i)));
                c.setCellStyle(fecha);
            }
            int r = 1;
            for (Map<String, Object> f : filas) {
                Row row = p.createRow(r++);
                row.createCell(0).setCellValue((String) f.get("area"));
                row.createCell(1).setCellValue((String) f.get("codigo"));
                row.createCell(2).setCellValue((String) f.get("labor"));
                row.createCell(3).setCellValue(Boolean.TRUE.equals(f.get("usaLote")) ? (String) f.get("fundo") : (String) f.get("fundoCodigo"));
                row.createCell(4).setCellValue((String) f.get("sector"));
                row.createCell(5).setCellValue((String) f.get("lote"));
                row.createCell(6).setCellValue((String) cab.get("unidad"));
                double[] v = (double[]) f.get("valores");
                for (int i = 0; i < v.length; i++) {
                    if (v[i] != 0) {
                        row.createCell(COLS.length + i).setCellValue(v[i]);
                    }
                }
            }
            int ultima = COLS.length + semanas.size() - 1;
            String a = CellReference.convertNumToColString(COLS.length);
            String b = CellReference.convertNumToColString(ultima);
            h.createCell(ultima + 1).setCellValue("total");
            for (int i = 1; i < r; i++) {
                p.getRow(i).createCell(ultima + 1).setCellFormula("SUM(" + a + (i + 1) + ":" + b + (i + 1) + ")");
            }
            p.createFreezePane(COLS.length, 1);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
