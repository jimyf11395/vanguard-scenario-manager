package pe.vanguard.scn.proyecciones.comun;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/** Lectura tolerante de celdas: usa el valor calculado de las fórmulas, nunca la fórmula. */
public final class Excel {
    private Excel() {
    }

    private static CellType tipo(Cell c) {
        return c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
    }

    public static String texto(Row r, Integer col) {
        if (r == null || col == null) {
            return "";
        }
        Cell c = r.getCell(col);
        if (c == null) {
            return "";
        }
        return switch (tipo(c)) {
            case STRING -> c.getStringCellValue().trim();
            case NUMERIC -> {
                double d = c.getNumericCellValue();
                yield d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
            }
            case BOOLEAN -> String.valueOf(c.getBooleanCellValue());
            default -> "";
        };
    }

    public static BigDecimal numero(Row r, Integer col) {
        if (r == null || col == null) {
            return null;
        }
        Cell c = r.getCell(col);
        if (c == null) {
            return null;
        }
        CellType t = tipo(c);
        if (t == CellType.NUMERIC) {
            double d = c.getNumericCellValue();
            return Double.isFinite(d) ? BigDecimal.valueOf(d) : null;
        }
        if (t == CellType.STRING) {
            String s = c.getStringCellValue().trim().replace(",", ".");
            try {
                return s.isEmpty() ? null : new BigDecimal(s);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    public static LocalDate fecha(Row r, Integer col) {
        if (r == null || col == null) {
            return null;
        }
        Cell c = r.getCell(col);
        if (c == null) {
            return null;
        }
        CellType t = tipo(c);
        if (t == CellType.NUMERIC) {
            double d = c.getNumericCellValue();
            if (d > 20000 && d < 80000) {
                return DateUtil.getLocalDateTime(d).toLocalDate();
            }
            return null;
        }
        if (t == CellType.STRING) {
            String s = c.getStringCellValue().trim();
            for (String p : new String[]{"yyyy-MM-dd", "dd/MM/yyyy", "d/M/yyyy"}) {
                try {
                    return LocalDate.parse(s, DateTimeFormatter.ofPattern(p));
                } catch (Exception ignored) {
                    // siguiente patrón
                }
            }
        }
        return null;
    }

    /** Índice de columnas por encabezado normalizado ("Fecha Poda" -> "fechapoda"). Conserva la primera aparición. */
    public static Map<String, Integer> encabezados(Sheet s, int fila) {
        Map<String, Integer> m = new HashMap<>();
        Row r = s.getRow(fila);
        if (r == null) {
            return m;
        }
        for (Cell c : r) {
            String n = Textos.normalizar(texto(r, c.getColumnIndex()));
            if (!n.isEmpty()) {
                m.putIfAbsent(n, c.getColumnIndex());
            }
        }
        return m;
    }
}
