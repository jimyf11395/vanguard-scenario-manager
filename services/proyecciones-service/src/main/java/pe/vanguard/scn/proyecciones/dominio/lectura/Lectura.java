package pe.vanguard.scn.proyecciones.dominio.lectura;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Estructura normalizada que produce cualquier lector, sin importar el formato del Excel. */
public final class Lectura {
    private Lectura() {
    }

    /** Una fila del Excel: identificación del lote, eventos fenológicos y volumen por lunes de semana. */
    public static final class Fila {
        public final int filaExcel;
        public String fundo = "";
        public String sector = "";
        public String lote = "";
        public String variedad = "";
        /** tipo de evento -> fecha (PODA, CIANAMIDA, INICIO_COSECHA, FIN_COSECHA). */
        public final Map<String, LocalDate> eventos = new LinkedHashMap<>();
        /** tipo de evento -> IMPORTADO | CALCULADO. */
        public final Map<String, String> origenEventos = new LinkedHashMap<>();
        /** lunes de la semana -> cantidad en la unidad que trae el Excel. */
        public final TreeMap<LocalDate, BigDecimal> volumen = new TreeMap<>();
        public final List<String> advertencias = new ArrayList<>();
        public final List<String> errores = new ArrayList<>();

        public Fila(int filaExcel) {
            this.filaExcel = filaExcel;
        }

        public void evento(String tipo, LocalDate fecha, String origen) {
            if (fecha != null) {
                eventos.put(tipo, fecha);
                origenEventos.put(tipo, origen);
            }
        }

        public void sumar(LocalDate semana, BigDecimal valor) {
            if (valor != null && valor.signum() != 0) {
                volumen.merge(lunes(semana), valor, BigDecimal::add);
            }
        }
    }

    /** Resultado de leer una hoja completa. */
    public static final class Resultado {
        public String etapa;
        public String unidad;
        public final List<Fila> filas = new ArrayList<>();
        public final List<String> erroresGenerales = new ArrayList<>();
    }

    public static LocalDate lunes(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
