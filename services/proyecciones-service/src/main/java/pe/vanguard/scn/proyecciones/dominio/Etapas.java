package pe.vanguard.scn.proyecciones.dominio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.proyecciones.comun.Db;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Etapas canónicas del volumen, iguales para todos los cultivos. El volumen se guarda siempre en kg
 * de la etapa base del escenario; las demás etapas se derivan con sch_regla.tm_fco_factor_conversion.
 */
@ApplicationScoped
public class Etapas {
    public static final List<String> ORDEN = List.of("KG_CAMPO", "KG_PROCESO", "KG_EXPORTABLE");
    public static final Map<String, String> NOMBRES = Map.of(
            "KG_CAMPO", "Kg campo", "KG_PROCESO", "Kg proceso", "KG_EXPORTABLE", "Kg exportable");

    @Inject
    Db db;

    /** Factor para pasar de la etapa base a cada etapa alcanzable del cultivo (la base tiene 1). */
    public Map<String, Double> factoresDesde(String cultivo, String base) {
        Map<String, Map<String, Double>> g = new LinkedHashMap<>();
        for (Map<String, Object> f : db.filas("""
                SELECT fco_v_etapa_origen AS "o", fco_v_etapa_destino AS "d", fco_de_factor AS "f"
                FROM sch_regla.tm_fco_factor_conversion
                WHERE fco_v_cultivo_codigo = ? AND fco_bo_flg_eliminacion = FALSE
                """, cultivo)) {
            double v = ((BigDecimal) f.get("f")).doubleValue();
            g.computeIfAbsent((String) f.get("o"), k -> new LinkedHashMap<>()).put((String) f.get("d"), v);
            g.computeIfAbsent((String) f.get("d"), k -> new LinkedHashMap<>()).put((String) f.get("o"), 1 / v);
        }
        Map<String, Double> out = new LinkedHashMap<>();
        out.put(base, 1.0);
        Deque<String> cola = new ArrayDeque<>(List.of(base));
        while (!cola.isEmpty()) {
            String e = cola.poll();
            for (Map.Entry<String, Double> x : g.getOrDefault(e, Map.of()).entrySet()) {
                if (!out.containsKey(x.getKey())) {
                    out.put(x.getKey(), out.get(e) * x.getValue());
                    cola.add(x.getKey());
                }
            }
        }
        Map<String, Double> ordenado = new LinkedHashMap<>();
        for (String e : ORDEN) {
            if (out.containsKey(e)) {
                ordenado.put(e, out.get(e));
            }
        }
        return ordenado;
    }

    public List<Map<String, Object>> describir(String cultivo, String base) {
        List<Map<String, Object>> l = new ArrayList<>();
        factoresDesde(cultivo, base).forEach((e, f) -> l.add(Map.of("codigo", e, "nombre", NOMBRES.get(e), "factor", f)));
        return l;
    }
}
