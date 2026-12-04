package pe.vanguard.scn.proyecciones.dominio;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.WebSearchTool20250305;
import com.anthropic.models.messages.WebSearchTool20260209;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.NegocioException;
import pe.vanguard.scn.proyecciones.comun.UuidV7;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio.Auditor;
import pe.vanguard.scn.proyecciones.dominio.FactorServicio.NuevoFactor;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Asistente de IA (Claude) para la capa de factores. Lee el escenario, opcionalmente busca información actual en la web
 * (ENFEN, SENAMHI, paros, puertos) y propone factores cuantificados. Nada se aplica solo: el planner revisa cada propuesta,
 * ve su impacto simulado y decide si la agrega. Cada consulta queda en sch_escenario.ta_sia_sugerencia_ia.
 */
@ApplicationScoped
public class IaServicio {

    private static final Logger LOG = Logger.getLogger(IaServicio.class);

    /** Modelo por defecto: rápido y económico. */
    @ConfigProperty(name = "scn.ia.modelo", defaultValue = "claude-haiku-5-5")
    String modelo;
    /** Modelo al que se escala cuando el planner pide una respuesta más completa. */
    @ConfigProperty(name = "scn.ia.modelo-avanzado", defaultValue = "claude-opus-5-5")
    String modeloAvanzado;
    @ConfigProperty(name = "scn.ia.api-key")
    Optional<String> apiKey;
    @ConfigProperty(name = "scn.ia.busqueda-web", defaultValue = "true")
    boolean busquedaWebPermitida;
    /** Opcional: URL de un gateway corporativo (APISIX) delante de la API de Anthropic. */
    @ConfigProperty(name = "scn.ia.base-url")
    Optional<String> baseUrl;

    @Inject
    Db db;
    @Inject
    EscenarioServicio escenarios;
    @Inject
    FactorServicio factores;
    @Inject
    ObjectMapper mapper;

    private volatile AnthropicClient cliente;

    public boolean habilitada() {
        return apiKey.filter(k -> !k.isBlank()).isPresent();
    }

    public Map<String, Object> estado() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("habilitada", habilitada());
        m.put("modelo", modelo);
        m.put("modeloAvanzado", modeloAvanzado);
        m.put("busquedaWeb", habilitada() && busquedaWebPermitida);
        return m;
    }

    private AnthropicClient cliente() {
        if (cliente == null) {
            synchronized (this) {
                if (cliente == null) {
                    AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().apiKey(apiKey.orElseThrow()).timeout(Duration.ofMinutes(5));
                    baseUrl.filter(u -> !u.isBlank()).ifPresent(b::baseUrl);
                    cliente = b.build();
                }
            }
        }
        return cliente;
    }

    // ------------------------------------------------------------------ prompts

    private static final String SISTEMA = """
            Eres un analista agronómico que apoya a los planners de proyecciones de cosecha de uva de mesa y arándano de una \
            agroexportadora en la costa del Perú. Tu trabajo es traducir información sobre riesgos (clima, El Niño o La Niña costero, \
            huelgas y paros, cambios de poda, sanidad, disponibilidad de personal, logística, agua) en factores de ajuste cuantificados \
            para un escenario de proyección. Un planner revisa cada factor que propones, ve su impacto simulado y decide si lo aplica.

            Cómo calcula el sistema un factor (por lote y semana, ponderado por la probabilidad):
            - dias: desplaza toda la curva de los lotes del alcance. Negativo adelanta la cosecha, positivo la retrasa.
            - volumenPct: cambia el volumen de las semanas entre fechaDesde y fechaHasta; sin fechas, toda la campaña.
            - capacidadPct: fracción de la cosecha que no se puede hacer entre fechaDesde y fechaHasta. De eso, recuperaPct se cosecha en \
            las semanasRecuperacion siguientes y el resto se pierde. Necesita fechas.
            - Tipo PODA: lista de lotes con los días que se mueve su poda o cianamida; desplaza la curva de cada lote. No usa los demás efectos.
            - probabilidad (0 a 100): el efecto se multiplica por ella, así que el resultado es un valor esperado. Usa 100 solo si el evento ya es un hecho.

            Criterios:
            - Usa solo los tipos y subtipos del catálogo. Parte de los valores de referencia del cultivo y la intensidad, y ajústalos \
            solo cuando la información lo justifique; explica el porqué en justificacion.
            - Escribe fundos, variedades y lotes exactamente como aparecen en los datos; "*" significa todos.
            - Fechas en formato yyyy-mm-dd dentro de la campaña, o "" cuando el efecto aplica a toda la campaña.
            - Los campos que no aplican al tipo van en 0, y lotes va vacío fuera de PODA.
            - No inventes hechos ni fuentes. Lo que dijo el planner lleva fuente "Indicado por el usuario"; lo que salga de la \
            investigación web lleva el medio y la fecha. Si es una suposición tuya, anótala en supuestos y usa confianza BAJA o MEDIA.
            - Si no sabes en qué zona están los fundos, dilo en supuestos en lugar de asumirla en silencio.
            - No repitas factores que el escenario ya tiene; si alguno debería cambiar, dilo en el resumen.
            - Si la consulta no da base para ningún factor, devuelve factores vacío y explica en el resumen qué información faltaría.
            - En riesgosNoModelados anota riesgos relevantes que estos efectos no pueden expresar (calibre, condición de fruta, precio...).
            - Escribe en español, claro y breve. El resumen va en dos a cuatro oraciones.""";

    private static Map<String, Object> obj(Map<String, Object> props) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "object");
        m.put("properties", props);
        m.put("required", new ArrayList<>(props.keySet()));
        m.put("additionalProperties", false);
        return m;
    }

    private static Map<String, Object> t(String tipo, String descripcion) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", tipo);
        m.put("description", descripcion);
        return m;
    }

    private static Map<String, Object> esquema() {
        Map<String, Object> lote = new LinkedHashMap<>();
        lote.put("fundo", t("string", "Fundo del lote, tal como aparece en los datos."));
        lote.put("lote", t("string", "Código del lote."));
        lote.put("dias", t("number", "Días que se mueve la poda (negativo adelanta)."));
        Map<String, Object> f = new LinkedHashMap<>();
        Map<String, Object> tipo = t("string", "Tipo de factor del catálogo.");
        tipo.put("enum", Factores.TIPOS);
        f.put("tipo", tipo);
        f.put("subtipo", t("string", "Código de subtipo del catálogo."));
        f.put("intensidad", t("string", "Intensidad de referencia usada (LEVE, MODERADA, FUERTE; en ENOS: DEBIL, MODERADO, FUERTE, EXTRAORDINARIO) o \"\"."));
        f.put("nombre", t("string", "Nombre corto del factor, máximo 80 caracteres."));
        f.put("justificacion", t("string", "Por qué se propone y de dónde salen los valores."));
        f.put("fuente", t("string", "Fuente de la información."));
        Map<String, Object> conf = t("string", "Confianza en la propuesta.");
        conf.put("enum", List.of("ALTA", "MEDIA", "BAJA"));
        f.put("confianza", conf);
        f.put("fundo", t("string", "Fundo afectado o \"*\" para todos."));
        f.put("variedad", t("string", "Variedad afectada o \"*\" para todas."));
        f.put("fechaDesde", t("string", "Inicio del efecto (yyyy-mm-dd) o \"\"."));
        f.put("fechaHasta", t("string", "Fin del efecto (yyyy-mm-dd) o \"\"."));
        f.put("probabilidad", t("number", "Probabilidad de ocurrencia, 0 a 100."));
        f.put("volumenPct", t("number", "Cambio de volumen en %, -90 a 50."));
        f.put("dias", t("number", "Desplazamiento de la curva en días, -60 a 60."));
        f.put("capacidadPct", t("number", "Cosecha que no se puede hacer en la ventana, 0 a 100."));
        f.put("recuperaPct", t("number", "Parte de lo no cosechado que se recupera después, 0 a 100."));
        f.put("semanasRecuperacion", t("integer", "Semanas en que se recupera, 0 a 8."));
        Map<String, Object> lotes = new LinkedHashMap<>();
        lotes.put("type", "array");
        lotes.put("items", obj(lote));
        f.put("lotes", lotes);
        Map<String, Object> raiz = new LinkedHashMap<>();
        raiz.put("resumen", t("string", "Lectura general en dos a cuatro oraciones."));
        raiz.put("supuestos", Map.of("type", "array", "items", Map.of("type", "string")));
        raiz.put("riesgosNoModelados", Map.of("type", "array", "items", Map.of("type", "string")));
        raiz.put("factores", Map.of("type", "array", "items", obj(f)));
        return obj(raiz);
    }

    // ------------------------------------------------------------------ contexto del escenario

    @SuppressWarnings("unchecked")
    String contexto(UUID id) {
        Map<String, Object> curva = escenarios.curva(id);
        Map<String, Object> esc = (Map<String, Object>) curva.get("escenario");
        Map<String, Object> cam = (Map<String, Object>) curva.get("campania");
        List<String> semanas = (List<String>) curva.get("semanas");
        StringBuilder sb = new StringBuilder();
        sb.append("Hoy: ").append(LocalDate.now()).append('\n');
        sb.append("Escenario: ").append(esc.get("nombre")).append(" (").append(esc.get("tipo")).append(", corte ").append(esc.get("fechaCorte"))
                .append(", estado ").append(esc.get("estado")).append(")\n");
        sb.append("Cultivo: ").append(cam.get("cultivoNombre")).append(" (código ").append(cam.get("cultivoCodigo")).append(")")
                .append(" · unidad de negocio ").append(cam.get("unidadNegocio"))
                .append(" · campaña ").append(cam.get("codigo")).append(" del ").append(cam.get("fechaInicio")).append(" al ").append(cam.get("fechaFin")).append('\n');
        sb.append("Unidad de la curva: kg de ").append(esc.get("etapaBase")).append(", semanas ISO de lunes a domingo.\n\n");

        double[] total = new double[semanas.size()];
        sb.append("Grupos (fundo | ").append(cam.get("etiquetaSector")).append(" | variedad | año productivo | lotes | kg | semana pico | primera–última semana con volumen):\n");
        for (Map<String, Object> g : (Iterable<Map<String, Object>>) curva.get("grupos")) {
            double[] v = (double[]) g.get("ajustado");
            double t = 0;
            int pico = 0, ini = -1, fin = -1;
            for (int i = 0; i < v.length; i++) {
                total[i] += v[i];
                t += v[i];
                if (v[i] > v[pico]) {
                    pico = i;
                }
                if (v[i] > 0.5) {
                    fin = i;
                    if (ini < 0) {
                        ini = i;
                    }
                }
            }
            sb.append("- ").append(g.get("fundo")).append(" | ").append(g.get("sector")).append(" | ").append(g.get("variedad")).append(" | ")
                    .append(g.get("anio")).append(" | ").append(g.get("lotes")).append(" | ").append(Math.round(t)).append(" | ")
                    .append(ini < 0 ? "—" : semanas.get(pico)).append(" | ").append(ini < 0 ? "—" : semanas.get(ini) + "–" + semanas.get(fin)).append('\n');
        }
        sb.append("\nCurva total semanal (lunes: kg):\n");
        for (int i = 0; i < semanas.size(); i++) {
            if (total[i] > 0.5) {
                sb.append(semanas.get(i)).append(": ").append(Math.round(total[i])).append('\n');
            }
        }
        sb.append("\nLotes (fundo | lote | variedad | fecha poda | fecha cianamida | kg):\n");
        for (Map<String, Object> l : factores.lotes(id)) {
            sb.append("- ").append(l.get("fundo")).append(" | ").append(l.get("lote")).append(" | ").append(l.get("variedad")).append(" | ")
                    .append(Optional.ofNullable(l.get("poda")).orElse("—")).append(" | ").append(Optional.ofNullable(l.get("cianamida")).orElse("—"))
                    .append(" | ").append(Math.round(((Number) l.get("kg")).doubleValue())).append('\n');
        }
        List<Map<String, Object>> existentes = (List<Map<String, Object>>) curva.get("factores");
        sb.append("\nFactores que el escenario ya tiene:\n");
        if (existentes.isEmpty()) {
            sb.append("(ninguno)\n");
        }
        for (Map<String, Object> f : existentes) {
            sb.append("- ").append(f.get("tipo")).append('/').append(f.get("subtipo")).append(" «").append(f.get("nombre")).append("» ")
                    .append(Boolean.TRUE.equals(f.get("activo")) ? "activo" : "inactivo").append(", prob ").append(f.get("probabilidad"))
                    .append("%, ").append(f.get("desde") == null ? "toda la campaña" : f.get("desde") + " a " + f.get("hasta"))
                    .append(", parámetros ").append(f.get("parametros")).append(", alcance ").append(f.get("alcance"))
                    .append(", impacto ").append(f.get("impactoKg")).append(" kg\n");
        }
        try {
            String cultivo = (String) cam.get("cultivoCodigo");
            List<Map<String, Object>> cat = new ArrayList<>();
            for (Map<String, Object> tp : Factores.catalogo()) {
                Map<String, Object> c = new LinkedHashMap<>(tp);
                c.put("subtipos", ((List<Map<String, Object>>) tp.get("subtipos")).stream().map(s -> {
                    Map<String, Object> x = new LinkedHashMap<>(s);
                    x.put("valores", ((Map<String, Object>) s.get("valores")).getOrDefault(cultivo, Map.of()));
                    return x;
                }).toList());
                cat.add(c);
            }
            sb.append("\nCatálogo de factores con valores de referencia para este cultivo (JSON):\n").append(mapper.writeValueAsString(cat)).append('\n');
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ consulta

    private static boolean esHaiku(String m) {
        return m.startsWith("claude-haiku");
    }

    private MessageCreateParams.Builder base(String m, OutputConfig.Effort esfuerzo) {
        MessageCreateParams.Builder b = MessageCreateParams.builder()
                .model(m)
                .maxTokens(MAX_TOKENS)
                .outputConfig(OutputConfig.builder().effort(esfuerzo).build());
        if (!esHaiku(m)) {
            // si el modelo declina por sus filtros de seguridad, el servidor reintenta con un modelo de respaldo (Haiku no lo tiene)
            b.putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"));
        }
        return b;
    }

    /** Tope de salida por llamada (incluye el razonamiento del modelo). Haiku y Opus admiten hasta 128K. */
    private static final long MAX_TOKENS = 64000L;

    /** Llama en streaming (con topes altos la llamada sin streaming puede exceder el tiempo de espera) y arma el mensaje final. */
    private Message llamar(MessageCreateParams params) {
        MessageAccumulator acc = MessageAccumulator.create();
        try (StreamResponse<RawMessageStreamEvent> st = cliente().messages().createStreaming(params)) {
            st.stream().forEach(acc::accumulate);
        }
        return acc.message();
    }

    private static String texto(Message m) {
        return m.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).collect(Collectors.joining("\n")).trim();
    }

    private static boolean es(Message m, StopReason r) {
        return m.stopReason().map(r::equals).orElse(false);
    }

    /** Investigación previa con búsqueda web: devuelve un informe breve con fuentes. */
    private String investigar(String m0, Map<String, Object> cam, String fundos, String consulta, long[] uso) {
        String pedido = """
                Hoy es %s. Busca información actual que sirva para proyectar la cosecha de %s de la campaña %s (del %s al %s) \
                de la unidad de negocio %s, fundos: %s.
                Prioriza: el último comunicado oficial del ENFEN (El Niño o La Niña costero) y los pronósticos de SENAMHI para la costa \
                peruana; paros agrarios o bloqueos de carreteras anunciados; cierres de puertos por oleaje; alertas fitosanitarias de SENASA; \
                disponibilidad de agua para riego.
                %s
                Responde con un informe breve en español, en viñetas: el hecho, su fecha y la fuente (medio y URL). \
                Si no encuentras información sobre un punto, dilo en una línea.""".formatted(LocalDate.now(), cam.get("cultivoNombre"),
                cam.get("codigo"), cam.get("fechaInicio"), cam.get("fechaFin"), cam.get("unidadNegocio"), fundos,
                consulta.isBlank() ? "" : "El planner pregunta además: " + consulta);
        MessageCreateParams.Builder pb = base(m0, OutputConfig.Effort.MEDIUM).addUserMessage(pedido);
        // Haiku usa la versión básica de la búsqueda web; los demás, la que filtra resultados
        if (esHaiku(m0)) {
            pb.addTool(WebSearchTool20250305.builder().maxUses(6L).build());
        } else {
            pb.addTool(WebSearchTool20260209.builder().maxUses(6L).build());
        }
        MessageCreateParams params = pb.build();
        Message m = llamar(params);
        sumarUso(uso, m);
        // la búsqueda corre en un ciclo del servidor; si se pausa, se reenvía la respuesta para que continúe
        for (int i = 0; i < 4 && es(m, StopReason.PAUSE_TURN); i++) {
            params = params.toBuilder().addMessage(m).build();
            m = llamar(params);
            sumarUso(uso, m);
        }
        if (es(m, StopReason.REFUSAL)) {
            return "";
        }
        return texto(m);
    }

    private static void sumarUso(long[] uso, Message m) {
        uso[0] += m.usage().inputTokens();
        uso[1] += m.usage().outputTokens();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> sugerir(UUID id, String consulta, boolean buscarWeb, boolean avanzado, Auditor a) {
        String modelo = avanzado ? modeloAvanzado : this.modelo;
        if (!habilitada()) {
            throw new NegocioException(503, "El asistente de IA no está configurado. Define ANTHROPIC_API_KEY en el entorno del servicio de proyecciones.");
        }
        String q = consulta == null ? "" : consulta.trim();
        boolean web = buscarWeb && busquedaWebPermitida;
        UUID sugerencia = UuidV7.nuevo();
        long[] uso = new long[2];
        Map<String, Object> esc = escenarios.detalle(id);
        Map<String, Object> cam = escenarios.campania((UUID) esc.get("campaniaId"));
        try {
            String ctx = contexto(id);
            String investigacion = "";
            if (web) {
                String fundos = factores.lotes(id).stream().map(l -> (String) l.get("fundo")).collect(Collectors.toCollection(TreeSet::new)).toString();
                investigacion = investigar(modelo, cam, fundos, q, uso);
            }
            StringBuilder u = new StringBuilder("Datos del escenario:\n").append(ctx);
            if (!investigacion.isBlank()) {
                u.append("\nInvestigación web de hoy (verifica que cada dato tenga fuente):\n").append(investigacion).append('\n');
            }
            u.append("\nConsulta del planner: ").append(q.isBlank()
                    ? "(sin texto) Propón los factores de riesgo más relevantes para esta campaña y su calendario, con probabilidades prudentes."
                    : q);
            Map<String, JsonValue> schema = new LinkedHashMap<>();
            esquema().forEach((k, v) -> schema.put(k, JsonValue.from(v)));
            MessageCreateParams params = base(modelo, OutputConfig.Effort.HIGH)
                    .system(SISTEMA)
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.HIGH)
                            .format(JsonOutputFormat.builder().schema(JsonOutputFormat.Schema.builder().putAllAdditionalProperties(schema).build()).build())
                            .build())
                    .addUserMessage(u.toString())
                    .build();
            Message m = llamar(params);
            sumarUso(uso, m);
            if (es(m, StopReason.REFUSAL)) {
                String det = m.stopDetails().map(Object::toString).orElse("");
                registrar(sugerencia, id, q, web, m.model().toString(), Map.of(), uso, "RECHAZADA", det, a);
                throw NegocioException.invalido("El asistente no pudo responder esta consulta. Reformúlala con información agronómica concreta.");
            }
            if (es(m, StopReason.MAX_TOKENS)) {
                registrar(sugerencia, id, q, web, m.model().toString(), Map.of(), uso, "ERROR", "Respuesta cortada por longitud", a);
                throw NegocioException.invalido("La respuesta del asistente se cortó por longitud. Vuelve a intentarlo o pídesela a Opus.");
            }
            Map<String, Object> r = mapper.readValue(texto(m), Map.class);
            Map<String, Object> out = armar(id, sugerencia, r);
            out.put("investigacion", investigacion);
            out.put("modelo", m.model().toString());
            out.put("avanzado", avanzado);
            Map<String, Object> guardar = new LinkedHashMap<>(r);
            guardar.put("investigacion", investigacion);
            registrar(sugerencia, id, q, web, m.model().toString(), guardar, uso, "OK", "", a);
            return out;
        } catch (NegocioException e) {
            throw e;
        } catch (UnauthorizedException | PermissionDeniedException e) {
            registrar(sugerencia, id, q, web, modelo, Map.of(), uso, "ERROR", e.getMessage(), a);
            throw new NegocioException(503, "La clave de API de Anthropic no es válida o no tiene permiso para este modelo.");
        } catch (RateLimitException e) {
            registrar(sugerencia, id, q, web, modelo, Map.of(), uso, "ERROR", e.getMessage(), a);
            throw new NegocioException(429, "Se alcanzó el límite de uso del asistente de IA. Intenta de nuevo en unos minutos.");
        } catch (AnthropicServiceException e) {
            LOG.warnf("Error del servicio de IA (%d): %s", e.statusCode(), e.getMessage());
            registrar(sugerencia, id, q, web, modelo, Map.of(), uso, "ERROR", e.getMessage(), a);
            throw new NegocioException(e.statusCode() >= 500 ? 503 : 400, e.statusCode() >= 500
                    ? "El servicio de IA no está disponible en este momento. Intenta de nuevo en unos minutos."
                    : "El servicio de IA rechazó la consulta: " + e.getMessage());
        } catch (AnthropicIoException e) {
            registrar(sugerencia, id, q, web, modelo, Map.of(), uso, "ERROR", e.getMessage(), a);
            throw new NegocioException(503, "No se pudo conectar con el servicio de IA. Revisa la salida a internet del servicio.");
        } catch (Exception e) {
            LOG.error("Error en el asistente de IA", e);
            registrar(sugerencia, id, q, web, modelo, Map.of(), uso, "ERROR", String.valueOf(e.getMessage()), a);
            throw new NegocioException(500, "No se pudo interpretar la respuesta del asistente de IA.");
        }
    }

    /** Convierte la respuesta en factores del sistema (resolviendo fundos y lotes) y simula el impacto de cada uno. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> armar(UUID id, UUID sugerencia, Map<String, Object> r) {
        List<Map<String, Object>> lotes = factores.lotes(id);
        Map<String, String> loteId = new HashMap<>();
        Map<String, String> fundos = new HashMap<>();
        Map<String, String> variedades = new HashMap<>();
        for (Map<String, Object> l : lotes) {
            loteId.put(clave(l.get("fundo")) + "|" + clave(l.get("lote")), l.get("id").toString());
            fundos.put(clave(l.get("fundo")), (String) l.get("fundo"));
            variedades.put(clave(l.get("variedad")), (String) l.get("variedad"));
        }
        List<Map<String, Object>> propuestas = new ArrayList<>();
        List<NuevoFactor> validos = new ArrayList<>();
        List<Integer> indice = new ArrayList<>();
        for (Map<String, Object> f : (List<Map<String, Object>>) r.getOrDefault("factores", List.of())) {
            Map<String, Object> p = new LinkedHashMap<>();
            List<String> avisos = new ArrayList<>();
            String fundo = resolver(f.get("fundo"), fundos, "El fundo", avisos);
            String variedad = resolver(f.get("variedad"), variedades, "La variedad", avisos);
            Map<String, Object> par = new LinkedHashMap<>();
            String tipo = String.valueOf(f.get("tipo"));
            if ("PODA".equals(tipo)) {
                Map<String, Double> dl = new LinkedHashMap<>();
                for (Map<String, Object> l : (List<Map<String, Object>>) f.getOrDefault("lotes", List.of())) {
                    String k = loteId.get(clave(l.get("fundo")) + "|" + clave(l.get("lote")));
                    if (k == null) {
                        avisos.add("El lote " + l.get("fundo") + " " + l.get("lote") + " no está en el escenario.");
                    } else {
                        dl.put(k, ((Number) l.get("dias")).doubleValue());
                    }
                }
                par.put("lotes", dl);
            } else {
                for (String k : List.of("volumenPct", "dias", "capacidadPct", "recuperaPct", "semanasRecuperacion")) {
                    par.put(k, f.get(k));
                }
            }
            Map<String, Object> alcance = new LinkedHashMap<>();
            alcance.put("fundo", fundo);
            alcance.put("variedad", variedad);
            NuevoFactor nf = new NuevoFactor(tipo, (String) f.get("subtipo"), (String) f.get("intensidad"), (String) f.get("nombre"),
                    (String) f.get("justificacion"), alcance, fechaIa(f.get("fechaDesde"), avisos), fechaIa(f.get("fechaHasta"), avisos),
                    ((Number) f.getOrDefault("probabilidad", 100)).doubleValue(), par, "IA", sugerencia, (String) f.get("fuente"), true);
            p.put("factor", nf);
            p.put("justificacion", f.get("justificacion"));
            p.put("confianza", f.get("confianza"));
            try {
                factores.normalizar(id, nf);
                indice.add(propuestas.size());
                validos.add(nf);
            } catch (NegocioException e) {
                avisos.add(e.getMessage());
                p.put("invalida", true);
            }
            p.put("avisos", avisos);
            propuestas.add(p);
        }
        Map<String, Object> sim = factores.simular(id, validos);
        for (Map<String, Object> x : (List<Map<String, Object>>) sim.get("impactos")) {
            Map<String, Object> p = propuestas.get(indice.get((int) x.get("indice")));
            p.put("impactoKg", x.get("impactoKg"));
            p.put("impactoPct", x.get("impactoPct"));
            p.put("kgMovidos", x.get("kgMovidos"));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sugerenciaId", sugerencia);
        out.put("resumen", r.getOrDefault("resumen", ""));
        out.put("supuestos", r.getOrDefault("supuestos", List.of()));
        out.put("riesgosNoModelados", r.getOrDefault("riesgosNoModelados", List.of()));
        out.put("propuestas", propuestas);
        out.put("simulacion", sim);
        return out;
    }

    private static String clave(Object o) {
        return o == null ? "" : o.toString().trim().toLowerCase(Locale.ROOT);
    }

    private static String resolver(Object v, Map<String, String> validos, String que, List<String> avisos) {
        String k = clave(v);
        if (k.isEmpty() || "*".equals(k)) {
            return "*";
        }
        String r = validos.get(k);
        if (r == null) {
            avisos.add(que + " «" + v + "» no está en el escenario; se aplica a todos.");
            return "*";
        }
        return r;
    }

    private static LocalDate fechaIa(Object o, List<String> avisos) {
        if (o == null || o.toString().isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(o.toString().trim());
        } catch (Exception e) {
            avisos.add("Fecha no válida: " + o + ".");
            return null;
        }
    }

    private void registrar(UUID sugerencia, UUID esc, String consulta, boolean web, String modeloUsado, Map<String, Object> respuesta,
                           long[] uso, String estado, String error, Auditor a) {
        try {
            db.ejecutar("""
                    INSERT INTO sch_escenario.ta_sia_sugerencia_ia
                        (sia_ui_id_sugerencia_ia, sia_ui_id_escenario, sia_v_consulta, sia_bo_flg_busqueda_web, sia_v_modelo, sia_js_respuesta,
                         sia_i_tokens_entrada, sia_i_tokens_salida, sia_v_estado, sia_v_error, sia_v_usuario_creacion, sia_v_usuario_modificacion, sia_v_ip)
                    VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?)
                    """, sugerencia, esc, consulta, web, modeloUsado.length() > 50 ? modeloUsado.substring(0, 50) : modeloUsado, db.json(respuesta),
                    (int) uso[0], (int) uso[1], estado, error == null ? "" : error.length() > 1000 ? error.substring(0, 1000) : error,
                    a.usuario(), a.usuario(), a.ip());
        } catch (Exception e) {
            LOG.error("No se pudo registrar la consulta de IA", e);
        }
    }

    /** Historial de consultas al asistente de un escenario. */
    public List<Map<String, Object>> historial(UUID id) {
        return db.filas("""
                SELECT sia_ui_id_sugerencia_ia AS "id", sia_v_consulta AS "consulta", sia_bo_flg_busqueda_web AS "busquedaWeb",
                       sia_v_modelo AS "modelo", sia_v_estado AS "estado", sia_v_error AS "error",
                       sia_i_tokens_entrada AS "tokensEntrada", sia_i_tokens_salida AS "tokensSalida",
                       sia_js_respuesta ->> 'resumen' AS "resumen",
                       sia_v_usuario_creacion AS "usuario", sia_dt_fecha_creacion AS "fecha"
                FROM sch_escenario.ta_sia_sugerencia_ia WHERE sia_ui_id_escenario = ? AND sia_bo_flg_eliminacion = FALSE
                ORDER BY sia_dt_fecha_creacion DESC LIMIT 20
                """, id);
    }

    /** Vuelve a abrir una consulta anterior: rearma sus propuestas (con su impacto sobre el escenario de hoy) sin llamar al modelo. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> abrir(UUID id, UUID sugerencia) {
        Map<String, Object> f = db.fila("""
                SELECT sia_v_consulta AS "consulta", sia_v_modelo AS "modelo", sia_v_estado AS "estado", sia_js_respuesta::text AS "respuesta"
                FROM sch_escenario.ta_sia_sugerencia_ia
                WHERE sia_ui_id_sugerencia_ia = ? AND sia_ui_id_escenario = ? AND sia_bo_flg_eliminacion = FALSE
                """, sugerencia, id).orElseThrow(() -> NegocioException.noEncontrado("Consulta al asistente"));
        if (!"OK".equals(f.get("estado"))) {
            throw NegocioException.invalido("Esa consulta no tuvo respuesta; vuelve a hacerla.");
        }
        try {
            Map<String, Object> r = mapper.readValue((String) f.get("respuesta"), Map.class);
            Map<String, Object> out = armar(id, sugerencia, r);
            String modeloUsado = (String) f.get("modelo");
            out.put("investigacion", r.getOrDefault("investigacion", ""));
            out.put("modelo", modeloUsado);
            out.put("avanzado", !esHaiku(modeloUsado));
            out.put("consulta", f.get("consulta"));
            return out;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw NegocioException.invalido("No se pudo leer la respuesta guardada de esa consulta.");
        }
    }
}
