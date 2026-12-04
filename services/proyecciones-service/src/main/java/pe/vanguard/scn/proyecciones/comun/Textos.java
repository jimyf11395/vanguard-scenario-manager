package pe.vanguard.scn.proyecciones.comun;

import java.text.Normalizer;
import java.util.Locale;

public final class Textos {
    private Textos() {
    }

    /** Minúsculas, sin tildes ni espacios ni signos: "APEX (FCM14-057) " -> "apexfcm14057". */
    public static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Código en mayúsculas con guiones bajos: "La Esperanza I" -> "LA_ESPERANZA_I". */
    public static String codigo(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        return n.length() > 30 ? n.substring(0, 30) : n;
    }

    public static String limpio(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }
}
