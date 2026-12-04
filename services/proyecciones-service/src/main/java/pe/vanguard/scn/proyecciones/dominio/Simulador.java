package pe.vanguard.scn.proyecciones.dominio;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reaplica en orden los ajustes del simulador sobre el volumen original de cada lote.
 * Es la única fuente de verdad: el frontend usa el mismo algoritmo para la vista previa,
 * pero lo que se publica es lo que calcula esta clase.
 *
 * Tipos de ajuste (sobre los lotes que cumplen el filtro):
 *  DESPLAZAMIENTO  valor = días; fija el desplazamiento de la curva (simula mover la poda).
 *  ESCALA          valor = factor; fija el multiplicador de volumen (1.10 = +10%).
 *  PUNTO           valor = kg objetivo del grupo en la semana; reparte la diferencia en proporción
 *                  a lo que aporta cada lote esa semana (o en partes iguales si el grupo está en 0).
 *  RESTABLECER     vuelve los lotes del filtro a su curva original.
 */
public final class Simulador {
    private Simulador() {
    }

    public static final class Lote {
        public final String fundo;
        public final String sector;
        public final String variedad;
        public final int anio;
        public final double[] base;
        int dias = 0;
        double escala = 1;
        double[] delta;

        public Lote(String fundo, String sector, String variedad, int anio, double[] base) {
            this.fundo = fundo;
            this.sector = sector;
            this.variedad = variedad;
            this.anio = anio;
            this.base = base;
            this.delta = new double[base.length];
        }

        public double[] valores() {
            double[] s = desplazar(base, dias);
            double[] out = new double[s.length];
            for (int i = 0; i < s.length; i++) {
                out[i] = Math.max(0, s[i] * escala + delta[i]);
            }
            return out;
        }
    }

    public record Filtro(String fundo, String sector, String variedad, Integer anio) {
        public static Filtro de(Map<String, Object> m) {
            Object a = m.get("anio");
            return new Filtro(str(m.get("fundo")), str(m.get("sector")), str(m.get("variedad")),
                    a == null || "*".equals(a) || "".equals(a) ? null : Integer.valueOf(a.toString()));
        }

        private static String str(Object o) {
            return o == null || "*".equals(o) || "".equals(o) ? null : o.toString();
        }

        boolean cumple(Lote l) {
            return cumple(l.fundo, l.sector, l.variedad, l.anio);
        }

        public boolean cumple(String f, String s, String v, int a) {
            return (fundo == null || fundo.equals(f)) && (sector == null || sector.equals(s))
                    && (variedad == null || variedad.equals(v)) && (anio == null || anio == a);
        }
    }

    public record Ajuste(String tipo, Filtro filtro, int semana, double valor) {
    }

    /** Desplaza la curva por días: +3 días mueve 3/7 del volumen de cada semana a la siguiente. Conserva el total. */
    public static double[] desplazar(double[] a, double dias) {
        if (dias == 0) {
            return a.clone();
        }
        double s = dias / 7.0;
        int k = (int) Math.floor(s);
        double fr = s - k;
        int n = a.length;
        double[] out = new double[n];
        for (int j = 0; j < n; j++) {
            if (a[j] == 0) {
                continue;
            }
            int p = Math.min(n - 1, Math.max(0, j + k));
            int q = Math.min(n - 1, Math.max(0, j + k + 1));
            out[p] += a[j] * (1 - fr);
            out[q] += a[j] * fr;
        }
        return out;
    }

    public static void aplicar(List<Lote> lotes, List<Ajuste> ajustes) {
        for (Ajuste aj : ajustes) {
            List<Lote> m = lotes.stream().filter(aj.filtro()::cumple).toList();
            switch (aj.tipo()) {
                case "DESPLAZAMIENTO" -> m.forEach(l -> l.dias = (int) Math.round(aj.valor()));
                case "ESCALA" -> m.forEach(l -> l.escala = aj.valor());
                case "RESTABLECER" -> m.forEach(l -> {
                    l.dias = 0;
                    l.escala = 1;
                    Arrays.fill(l.delta, 0);
                });
                case "PUNTO" -> punto(m, aj.semana(), aj.valor());
                default -> throw new IllegalArgumentException("Tipo de ajuste desconocido: " + aj.tipo());
            }
        }
    }

    private static void punto(List<Lote> m, int w, double objetivo) {
        if (m.isEmpty() || w < 0 || w >= m.get(0).base.length) {
            return;
        }
        double[] cur = new double[m.size()];
        double total = 0;
        for (int i = 0; i < m.size(); i++) {
            cur[i] = m.get(i).valores()[w];
            total += cur[i];
        }
        double diff = Math.max(0, objetivo) - total;
        for (int i = 0; i < m.size(); i++) {
            double share = total > 0 ? cur[i] / total : 1.0 / m.size();
            m.get(i).delta[w] += diff * share;
        }
    }

    public static double total(double[] a) {
        double t = 0;
        for (double x : a) {
            t += x;
        }
        return t;
    }

    static boolean igual(String a, String b) {
        return Objects.equals(a, b);
    }
}
