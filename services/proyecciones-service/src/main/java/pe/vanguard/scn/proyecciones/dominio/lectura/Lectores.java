package pe.vanguard.scn.proyecciones.dominio.lectura;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import pe.vanguard.scn.proyecciones.comun.Excel;
import pe.vanguard.scn.proyecciones.comun.Textos;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lectores por plantilla. Cada uno conoce un formato de Excel y devuelve la estructura estándar
 * {@link Lectura.Resultado}. Agregar un formato nuevo = agregar un método aquí y una fila en
 * sch_importacion.tm_pla_plantilla_importacion.
 */
public final class Lectores {
    private Lectores() {
    }

    public static Lectura.Resultado leer(String plantilla, Workbook wb, String hoja) {
        Sheet s = wb.getSheet(hoja);
        Lectura.Resultado r = new Lectura.Resultado();
        if (s == null) {
            r.erroresGenerales.add("El archivo no tiene la hoja '" + hoja + "'.");
            return r;
        }
        switch (plantilla) {
            case "GOA_CAJAS_V1" -> goa(s, r);
            case "PISCU_KG_V1" -> piscu(s, r);
            case "ESTANDAR_V1" -> estandar(s, r);
            default -> r.erroresGenerales.add("La plantilla " + plantilla + " no tiene lector.");
        }
        return r;
    }

    /** Columnas de semana: celdas del encabezado con fecha, hasta la primera columna TOTAL. */
    private static Map<Integer, LocalDate> semanas(Sheet s, int filaFechas, int filaCorte, int desdeCol) {
        Map<Integer, LocalDate> m = new LinkedHashMap<>();
        Row f = s.getRow(filaFechas);
        Row corte = s.getRow(filaCorte);
        if (f == null) {
            return m;
        }
        for (int c = desdeCol; c < f.getLastCellNum(); c++) {
            if ("total".equals(Textos.normalizar(Excel.texto(corte, c))) || "total".equals(Textos.normalizar(Excel.texto(f, c)))) {
                break;
            }
            LocalDate d = Excel.fecha(f, c);
            if (d != null) {
                m.put(c, Lectura.lunes(d));
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ GOA (uva)
    // Encabezado en fila 6, datos desde la fila 8. Cajas de 8.2 kg por semana.
    private static void goa(Sheet s, Lectura.Resultado r) {
        r.etapa = "KG_EXPORTABLE";
        r.unidad = "UNIDAD_COMERCIAL";
        Map<String, Integer> h = Excel.encabezados(s, 5);
        for (String c : new String[]{"farm", "lot", "variety"}) {
            if (!h.containsKey(c)) {
                r.erroresGenerales.add("No se encontró la columna '" + c + "' en la fila 6. ¿Es un Excel con formato GOA?");
                return;
            }
        }
        Map<Integer, LocalDate> sem = semanas(s, 5, 5, h.get("variety") + 1);
        if (sem.isEmpty()) {
            r.erroresGenerales.add("No se encontraron columnas de semana con fecha en la fila 6.");
            return;
        }
        for (int i = 7; i <= s.getLastRowNum(); i++) {
            Row row = s.getRow(i);
            String lote = Excel.texto(row, h.get("lot"));
            if (lote.isEmpty()) {
                continue;
            }
            Lectura.Fila f = new Lectura.Fila(i + 1);
            f.fundo = Textos.limpio(Excel.texto(row, h.get("farm")));
            f.lote = lote;
            f.variedad = Textos.limpio(Excel.texto(row, h.get("variety")));
            f.evento("PODA", Excel.fecha(row, h.get("pruningdate")), "IMPORTADO");
            f.evento("CIANAMIDA", Excel.fecha(row, h.get("cyanamidedate")), "IMPORTADO");
            f.evento("INICIO_COSECHA", Excel.fecha(row, h.get("harvest")), "IMPORTADO");
            for (Map.Entry<Integer, LocalDate> e : sem.entrySet()) {
                BigDecimal v = Excel.numero(row, e.getKey());
                if (v != null && v.signum() < 0) {
                    f.errores.add("Volumen negativo en la semana del " + e.getValue() + ".");
                }
                f.sumar(e.getValue(), v);
            }
            r.filas.add(f);
        }
    }

    // ------------------------------------------------------------------ Piscu (arándano)
    // Encabezado en fila 1, fechas de lunes en fila 2, datos desde la fila 4. Kg brutos de campo.
    private static void piscu(Sheet s, Lectura.Resultado r) {
        r.etapa = "KG_CAMPO";
        r.unidad = "KG";
        Map<String, Integer> h = Excel.encabezados(s, 0);
        for (String c : new String[]{"equipo", "lote", "variedad"}) {
            if (!h.containsKey(c)) {
                r.erroresGenerales.add("No se encontró la columna '" + c + "' en la fila 1. ¿Es un Excel con formato Piscu?");
                return;
            }
        }
        Integer colSemPoda = h.entrySet().stream().filter(e -> e.getKey().startsWith("semanaplantacion") || e.getKey().startsWith("semanapoda"))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        int desde = (colSemPoda != null ? colSemPoda : h.get("variedad")) + 1;
        Map<Integer, LocalDate> sem = semanas(s, 1, 0, desde);
        if (sem.isEmpty()) {
            r.erroresGenerales.add("No se encontraron fechas de semana en la fila 2.");
            return;
        }
        for (int i = 3; i <= s.getLastRowNum(); i++) {
            Row row = s.getRow(i);
            String lote = Excel.texto(row, h.get("lote"));
            if (lote.isEmpty() || Excel.texto(row, h.get("variedad")).isEmpty()) {
                continue;
            }
            Lectura.Fila f = new Lectura.Fila(i + 1);
            f.sector = Textos.limpio(Excel.texto(row, h.get("equipo")));
            f.lote = lote;
            f.variedad = Textos.limpio(Excel.texto(row, h.get("variedad")));
            for (Map.Entry<Integer, LocalDate> e : sem.entrySet()) {
                BigDecimal v = Excel.numero(row, e.getKey());
                if (v != null && v.signum() < 0) {
                    f.errores.add("Volumen negativo en la semana del " + e.getValue() + ".");
                }
                f.sumar(e.getValue(), v);
            }
            BigDecimal semPoda = colSemPoda == null ? null : Excel.numero(row, colSemPoda);
            if (semPoda != null) {
                LocalDate p = podaDesdeSemana(semPoda.intValue(), f.volumen.isEmpty() ? sem.values().iterator().next() : f.volumen.firstKey());
                if (p != null) {
                    // El Excel trae solo la semana de poda: se guarda el lunes de esa semana con origen CALCULADO.
                    f.evento("PODA", p, "CALCULADO");
                }
            }
            r.filas.add(f);
        }
    }

    /** Lunes de la semana ISO indicada, en el año más reciente que no pase de la referencia (inicio de cosecha). */
    static LocalDate podaDesdeSemana(int semana, LocalDate referencia) {
        if (semana < 1 || semana > 53) {
            return null;
        }
        for (int y = referencia.getYear(); y >= referencia.getYear() - 2; y--) {
            LocalDate base = LocalDate.of(y, 6, 1);
            if (semana > base.range(IsoFields.WEEK_OF_WEEK_BASED_YEAR).getMaximum()) {
                continue;
            }
            LocalDate d = base.with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, semana).with(DayOfWeek.MONDAY);
            if (!d.isAfter(referencia)) {
                return d;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Estándar (ambos cultivos)
    private static void estandar(Sheet s, Lectura.Resultado r) {
        Map<String, Integer> h = Excel.encabezados(s, 0);
        for (String c : new String[]{"lote", "etapa", "unidad"}) {
            if (!h.containsKey(c)) {
                r.erroresGenerales.add("Falta la columna '" + c + "' en la fila 1 de la hoja de proyección.");
                return;
            }
        }
        Map<Integer, LocalDate> sem = new LinkedHashMap<>();
        Row hdr = s.getRow(0);
        for (Cell c : hdr) {
            LocalDate d = Excel.fecha(hdr, c.getColumnIndex());
            if (d != null) {
                sem.put(c.getColumnIndex(), Lectura.lunes(d));
            }
        }
        for (int i = 1; i <= s.getLastRowNum(); i++) {
            Row row = s.getRow(i);
            String lote = Excel.texto(row, h.get("lote"));
            if (lote.isEmpty()) {
                continue;
            }
            Lectura.Fila f = new Lectura.Fila(i + 1);
            f.fundo = Textos.limpio(Excel.texto(row, h.get("fundo")));
            f.sector = Textos.limpio(Excel.texto(row, h.get("sector")));
            f.lote = lote;
            f.variedad = Textos.limpio(Excel.texto(row, h.get("variedad")));
            f.evento("PODA", Excel.fecha(row, h.get("fechapoda")), "IMPORTADO");
            f.evento("CIANAMIDA", Excel.fecha(row, h.get("fechacianamida")), "IMPORTADO");
            f.evento("INICIO_COSECHA", Excel.fecha(row, h.get("fechainiciocosecha")), "IMPORTADO");
            f.evento("FIN_COSECHA", Excel.fecha(row, h.get("fechafincosecha")), "IMPORTADO");
            String etapa = Excel.texto(row, h.get("etapa")).toUpperCase();
            String unidad = Excel.texto(row, h.get("unidad")).toUpperCase();
            if (r.etapa == null) {
                r.etapa = etapa;
                r.unidad = unidad;
            } else if (!r.etapa.equals(etapa) || !r.unidad.equals(unidad)) {
                f.errores.add("Todas las filas deben usar la misma etapa y unidad (" + r.etapa + " / " + r.unidad + ").");
            }
            for (Map.Entry<Integer, LocalDate> e : sem.entrySet()) {
                BigDecimal v = Excel.numero(row, e.getKey());
                if (v != null && v.signum() < 0) {
                    f.errores.add("Volumen negativo en la semana del " + e.getValue() + ".");
                }
                f.sumar(e.getValue(), v);
            }
            r.filas.add(f);
        }
        if (r.etapa != null && !java.util.List.of("KG_CAMPO", "KG_PROCESO", "KG_EXPORTABLE").contains(r.etapa)) {
            r.erroresGenerales.add("La etapa '" + r.etapa + "' no es válida. Usa KG_CAMPO, KG_PROCESO o KG_EXPORTABLE.");
        }
        if (r.unidad != null && !java.util.List.of("KG", "UNIDAD_COMERCIAL").contains(r.unidad)) {
            r.erroresGenerales.add("La unidad '" + r.unidad + "' no es válida. Usa KG o UNIDAD_COMERCIAL.");
        }
    }
}
