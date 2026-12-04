package pe.vanguard.scn.proyecciones.dominio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Capa de factores externos del escenario. Se aplica por lote, después de los ajustes manuales del simulador.
 *
 * Cada factor combina hasta tres efectos, siempre ponderados por su probabilidad (valor esperado; 100% = escenario de estrés):
 *  1. dias         desplaza toda la curva del lote (negativo adelanta, positivo retrasa). En PODA son días por lote.
 *  2. volumenPct   cambia el volumen de las semanas dentro de la ventana (fecha desde / hasta).
 *  3. capacidadPct quita esa fracción de la cosecha en la ventana (huelga, bloqueo, falta de personal) y devuelve
 *                  recuperaPct de lo no cosechado repartido en las semanasRecuperacion siguientes; el resto se pierde.
 * Una semana que cae parcialmente en la ventana recibe el efecto en proporción a los días que coinciden.
 */
public final class Factores {
    private Factores() {
    }

    public static final LocalDate SIN_FECHA = LocalDate.of(1900, 1, 1);
    public static final List<String> TIPOS = List.of("CLIMA", "ENOS", "HUELGA", "PODA", "SANIDAD", "MANO_OBRA", "LOGISTICA", "HIDRICO", "OTRO");

    public static final class LoteF {
        public final UUID lca;
        public final String fundo;
        public final String sector;
        public final String variedad;
        public final int anio;
        public double[] valores;

        public LoteF(UUID lca, String fundo, String sector, String variedad, int anio, double[] valores) {
            this.lca = lca;
            this.fundo = fundo;
            this.sector = sector;
            this.variedad = variedad;
            this.anio = anio;
            this.valores = valores;
        }
    }

    public record Factor(Object id, String tipo, Simulador.Filtro filtro, LocalDate desde, LocalDate hasta, double probabilidad,
                         double volumenPct, double dias, double capacidadPct, double recuperaPct, int semanasRecuperacion,
                         Map<UUID, Double> diasLote) {
    }

    /** Impacto de un factor: total antes y después de aplicarlo, y la diferencia por semana (kg base). */
    public record Impacto(Object id, double antes, double despues, double[] delta) {
        public double kg() {
            return despues - antes;
        }

        public double pct() {
            return antes == 0 ? 0 : (despues - antes) / antes * 100;
        }

        /** Kg que cambian de semana (lo que se mueve sin ganarse ni perderse). */
        public double movidos() {
            double mas = 0, menos = 0;
            for (double d : delta) {
                if (d > 0) {
                    mas += d;
                } else {
                    menos -= d;
                }
            }
            return Math.min(mas, menos);
        }
    }

    public static List<Impacto> aplicar(List<LocalDate> semanas, List<LoteF> lotes, List<Factor> factores) {
        int n = semanas.size();
        List<Impacto> out = new ArrayList<>();
        for (Factor f : factores) {
            double[] antes = suma(lotes, n);
            double p = Math.max(0, Math.min(100, f.probabilidad())) / 100.0;
            double[] frac = fracciones(semanas, f.desde(), f.hasta());
            int ultima = -1;
            for (int i = 0; i < n; i++) {
                if (frac[i] > 0) {
                    ultima = i;
                }
            }
            boolean poda = "PODA".equals(f.tipo()) && f.diasLote() != null && !f.diasLote().isEmpty();
            for (LoteF l : lotes) {
                double dias;
                if (poda) {
                    Double d = f.diasLote().get(l.lca);
                    if (d == null) {
                        continue;
                    }
                    dias = d;
                } else {
                    if (!f.filtro().cumple(l.fundo, l.sector, l.variedad, l.anio)) {
                        continue;
                    }
                    dias = f.dias();
                }
                if (dias != 0) {
                    l.valores = Simulador.desplazar(l.valores, dias * p);
                }
                if (f.volumenPct() != 0) {
                    for (int i = 0; i < n; i++) {
                        if (frac[i] > 0) {
                            l.valores[i] = Math.max(0, l.valores[i] * (1 + f.volumenPct() / 100.0 * p * frac[i]));
                        }
                    }
                }
                if (f.capacidadPct() > 0 && ultima >= 0) {
                    double quitado = 0;
                    for (int i = 0; i < n; i++) {
                        if (frac[i] > 0) {
                            double r = l.valores[i] * Math.min(1, f.capacidadPct() / 100.0 * p * frac[i]);
                            l.valores[i] -= r;
                            quitado += r;
                        }
                    }
                    int k = Math.max(0, f.semanasRecuperacion());
                    int hasta = Math.min(n - 1, ultima + k);
                    double recupera = quitado * Math.max(0, Math.min(100, f.recuperaPct())) / 100.0;
                    if (hasta > ultima && recupera > 0) {
                        for (int i = ultima + 1; i <= hasta; i++) {
                            l.valores[i] += recupera / (hasta - ultima);
                        }
                    }
                }
            }
            double[] despues = suma(lotes, n);
            double[] delta = new double[n];
            for (int i = 0; i < n; i++) {
                delta[i] = despues[i] - antes[i];
            }
            out.add(new Impacto(f.id(), Simulador.total(antes), Simulador.total(despues), delta));
        }
        return out;
    }

    /** Fracción de cada semana (lunes a domingo) que cae dentro de la ventana. Sin fechas = 1 en todas. */
    static double[] fracciones(List<LocalDate> semanas, LocalDate desde, LocalDate hasta) {
        double[] f = new double[semanas.size()];
        boolean sinDesde = desde == null || !desde.isAfter(SIN_FECHA);
        boolean sinHasta = hasta == null || !hasta.isAfter(SIN_FECHA);
        for (int i = 0; i < semanas.size(); i++) {
            LocalDate a = semanas.get(i), b = a.plusDays(6);
            LocalDate x = sinDesde || desde.isBefore(a) ? a : desde;
            LocalDate y = sinHasta || hasta.isAfter(b) ? b : hasta;
            long dias = y.isBefore(x) ? 0 : y.toEpochDay() - x.toEpochDay() + 1;
            f[i] = dias / 7.0;
        }
        return f;
    }

    static double[] suma(List<LoteF> lotes, int n) {
        double[] s = new double[n];
        for (LoteF l : lotes) {
            for (int i = 0; i < n; i++) {
                s[i] += l.valores[i];
            }
        }
        return s;
    }

    // ------------------------------------------------------------------ catálogo con valores de partida

    /** Valores de partida por intensidad: {volumenPct, dias, capacidadPct, recuperaPct, semanasRecuperacion}. */
    private static Map<String, Object> e(double vol, double dias, double cap, double rec, int sem) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("volumenPct", vol);
        m.put("dias", dias);
        m.put("capacidadPct", cap);
        m.put("recuperaPct", rec);
        m.put("semanasRecuperacion", sem);
        return m;
    }

    private static Map<String, Object> sub(String codigo, String nombre, String descripcion, double probabilidad,
                                           Map<String, Map<String, Object>> uva, Map<String, Map<String, Object>> ara) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigo", codigo);
        m.put("nombre", nombre);
        m.put("descripcion", descripcion);
        m.put("probabilidad", probabilidad);
        m.put("valores", Map.of("UVA", uva, "ARA", ara));
        return m;
    }

    private static Map<String, Map<String, Object>> niveles(Map<String, Object> leve, Map<String, Object> moderada, Map<String, Object> fuerte) {
        Map<String, Map<String, Object>> m = new LinkedHashMap<>();
        m.put("LEVE", leve);
        m.put("MODERADA", moderada);
        m.put("FUERTE", fuerte);
        return m;
    }

    private static Map<String, Object> tipo(String codigo, String nombre, String descripcion, List<String> efectos, List<Map<String, Object>> subtipos) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigo", codigo);
        m.put("nombre", nombre);
        m.put("descripcion", descripcion);
        m.put("efectos", efectos);
        m.put("subtipos", subtipos);
        return m;
    }

    /**
     * Catálogo de factores. Los valores son de partida y referenciales (experiencia de campañas con Niño costero 2017 y 2023,
     * paro agrario 2020 y lluvias en costa norte); el usuario los ve y los puede cambiar en cada factor. Calibrar con agronomía.
     */
    public static List<Map<String, Object>> catalogo() {
        List<String> tiempoVolumen = List.of("dias", "volumenPct");
        List<String> capacidad = List.of("capacidadPct", "recuperaPct", "semanasRecuperacion");
        Map<String, Map<String, Object>> enosUva = new LinkedHashMap<>();
        enosUva.put("DEBIL", e(-5, -4, 0, 0, 0));
        enosUva.put("MODERADO", e(-12, -7, 0, 0, 0));
        enosUva.put("FUERTE", e(-20, -10, 0, 0, 0));
        enosUva.put("EXTRAORDINARIO", e(-35, -14, 0, 0, 0));
        Map<String, Map<String, Object>> enosAra = new LinkedHashMap<>();
        enosAra.put("DEBIL", e(-8, -5, 0, 0, 0));
        enosAra.put("MODERADO", e(-15, -8, 0, 0, 0));
        enosAra.put("FUERTE", e(-25, -12, 0, 0, 0));
        enosAra.put("EXTRAORDINARIO", e(-40, -15, 0, 0, 0));
        Map<String, Map<String, Object>> ninaUva = new LinkedHashMap<>();
        ninaUva.put("DEBIL", e(0, 4, 0, 0, 0));
        ninaUva.put("MODERADO", e(-3, 7, 0, 0, 0));
        ninaUva.put("FUERTE", e(-6, 10, 0, 0, 0));
        Map<String, Map<String, Object>> ninaAra = new LinkedHashMap<>();
        ninaAra.put("DEBIL", e(0, 3, 0, 0, 0));
        ninaAra.put("MODERADO", e(-2, 6, 0, 0, 0));
        ninaAra.put("FUERTE", e(-5, 9, 0, 0, 0));
        return List.of(
                tipo("CLIMA", "Clima", "Eventos de temperatura, lluvia o radiación distintos a lo normal durante la ventana indicada.", tiempoVolumen, List.of(
                        sub("OLA_CALOR", "Ola de calor", "Temperaturas sobre lo normal: adelanta la maduración y baja calibre y rendimiento.", 100,
                                niveles(e(-4, -3, 0, 0, 0), e(-8, -5, 0, 0, 0), e(-15, -7, 0, 0, 0)),
                                niveles(e(-6, -3, 0, 0, 0), e(-12, -5, 0, 0, 0), e(-22, -7, 0, 0, 0))),
                        sub("LLUVIA", "Lluvias en cosecha", "Partidura, pudrición y días sin cosecha.", 100,
                                niveles(e(-8, 2, 0, 0, 0), e(-18, 4, 0, 0, 0), e(-30, 7, 0, 0, 0)),
                                niveles(e(-6, 0, 0, 0, 0), e(-12, 2, 0, 0, 0), e(-20, 3, 0, 0, 0))),
                        sub("FRIO_NUBOSIDAD", "Frío o baja radiación", "Temperaturas bajo lo normal o neblina persistente: retrasa la cosecha.", 100,
                                niveles(e(-2, 4, 0, 0, 0), e(-5, 7, 0, 0, 0), e(-8, 12, 0, 0, 0)),
                                niveles(e(-3, 5, 0, 0, 0), e(-6, 8, 0, 0, 0), e(-10, 14, 0, 0, 0))),
                        sub("HORAS_FRIO", "Baja acumulación de frío", "Brotación desuniforme después de la poda.", 100,
                                niveles(e(-5, 3, 0, 0, 0), e(-10, 6, 0, 0, 0), e(-15, 10, 0, 0, 0)),
                                niveles(e(-4, 3, 0, 0, 0), e(-8, 5, 0, 0, 0), e(-12, 8, 0, 0, 0))))),
                tipo("ENOS", "El Niño / La Niña", "Condición del Niño costero según ENFEN. Afecta sobre todo a la costa norte.", tiempoVolumen, List.of(
                        sub("NINO_COSTERO", "El Niño costero", "Calor y lluvias en la costa norte: adelanta la cosecha y reduce volumen.", 50, enosUva, enosAra),
                        sub("NINA_COSTERA", "La Niña costera", "Temperaturas bajo lo normal: retrasa la cosecha.", 50, ninaUva, ninaAra))),
                tipo("HUELGA", "Huelga o paro", "Días sin cosecha completa. Parte de la fruta se cosecha después y el resto se pierde.", capacidad, List.of(
                        sub("PARO_AGRARIO", "Paro agrario", "Paro de trabajadores agrícolas en la zona.", 30,
                                niveles(e(0, 0, 40, 75, 2), e(0, 0, 70, 70, 2), e(0, 0, 90, 60, 2)),
                                niveles(e(0, 0, 40, 50, 1), e(0, 0, 70, 40, 1), e(0, 0, 90, 30, 1))),
                        sub("BLOQUEO_VIAS", "Bloqueo de carreteras", "Bloqueos que impiden el traslado de personal o fruta.", 30,
                                niveles(e(0, 0, 30, 70, 2), e(0, 0, 60, 60, 2), e(0, 0, 80, 50, 2)),
                                niveles(e(0, 0, 30, 40, 1), e(0, 0, 60, 30, 1), e(0, 0, 80, 20, 1))))),
                tipo("PODA", "Cambio de poda por lote", "Mover la fecha de poda (o cianamida) de lotes específicos desplaza su curva los mismos días.", List.of("diasLote"), List.of(
                        sub("PODA", "Poda", "Nueva fecha de poda por lote.", 100, Map.of(), Map.of()),
                        sub("CIANAMIDA", "Cianamida", "Nueva fecha de aplicación de cianamida por lote (uva).", 100, Map.of(), Map.of()))),
                tipo("SANIDAD", "Plagas y enfermedades", "Pérdida de volumen por plagas, enfermedades o restricciones cuarentenarias.", tiempoVolumen, List.of(
                        sub("OIDIO", "Oídio", "", 100, niveles(e(-3, 0, 0, 0, 0), e(-7, 0, 0, 0, 0), e(-12, 0, 0, 0, 0)), niveles(e(-2, 0, 0, 0, 0), e(-5, 0, 0, 0, 0), e(-9, 0, 0, 0, 0))),
                        sub("BOTRYTIS", "Botrytis / pudrición", "", 100, niveles(e(-4, 0, 0, 0, 0), e(-9, 0, 0, 0, 0), e(-15, 0, 0, 0, 0)), niveles(e(-4, 0, 0, 0, 0), e(-8, 0, 0, 0, 0), e(-14, 0, 0, 0, 0))),
                        sub("TRIPS", "Trips / arañita", "", 100, niveles(e(-2, 0, 0, 0, 0), e(-5, 0, 0, 0, 0), e(-9, 0, 0, 0, 0)), niveles(e(-2, 0, 0, 0, 0), e(-5, 0, 0, 0, 0), e(-9, 0, 0, 0, 0))),
                        sub("CUARENTENA", "Restricción cuarentenaria", "Fruta que no califica para algunos mercados (mosca de la fruta, Lobesia...).", 50,
                                niveles(e(-3, 0, 0, 0, 0), e(-8, 0, 0, 0, 0), e(-15, 0, 0, 0, 0)), niveles(e(-3, 0, 0, 0, 0), e(-8, 0, 0, 0, 0), e(-15, 0, 0, 0, 0))))),
                tipo("MANO_OBRA", "Disponibilidad de personal", "Falta de cosechadores en las semanas pico (competencia entre empresas de la zona).", capacidad, List.of(
                        sub("ESCASEZ_COSECHADORES", "Escasez de cosechadores", "", 50,
                                niveles(e(0, 0, 10, 85, 1), e(0, 0, 20, 75, 2), e(0, 0, 35, 65, 2)),
                                niveles(e(0, 0, 10, 60, 1), e(0, 0, 20, 50, 1), e(0, 0, 35, 40, 1))))),
                tipo("LOGISTICA", "Logística", "Cierre de puertos por oleaje anómalo o falta de contenedores: fruta que no se cosecha a tiempo.", capacidad, List.of(
                        sub("CIERRE_PUERTO", "Cierre de puertos", "", 40,
                                niveles(e(0, 0, 15, 90, 1), e(0, 0, 30, 85, 2), e(0, 0, 50, 75, 2)),
                                niveles(e(0, 0, 15, 70, 1), e(0, 0, 30, 60, 1), e(0, 0, 50, 50, 1))))),
                tipo("HIDRICO", "Agua", "Restricción de riego por sequía o turnos de agua del proyecto de irrigación.", tiempoVolumen, List.of(
                        sub("RESTRICCION_RIEGO", "Restricción de riego", "", 50,
                                niveles(e(-5, 0, 0, 0, 0), e(-10, 0, 0, 0, 0), e(-20, 0, 0, 0, 0)),
                                niveles(e(-6, 0, 0, 0, 0), e(-12, 0, 0, 0, 0), e(-22, 0, 0, 0, 0))))),
                tipo("OTRO", "Otro factor", "Cualquier otro efecto: se ingresan los valores directamente.", List.of("dias", "volumenPct", "capacidadPct", "recuperaPct", "semanasRecuperacion"), List.of(
                        sub("OTRO", "Otro", "", 100, Map.of(), Map.of()))));
    }
}
