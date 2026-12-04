package pe.vanguard.scn.maestro.dominio;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.maestro.comun.Db;
import pe.vanguard.scn.maestro.comun.NegocioException;
import pe.vanguard.scn.maestro.comun.Textos;
import pe.vanguard.scn.maestro.comun.UuidV7;
import pe.vanguard.scn.maestro.integracion.Eventos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Reglas del maestro agrícola (modelo v2).
 * - El cultivo es también la unidad de negocio: fundos y campañas cuelgan del cultivo.
 * - El sistema de cultivo es del lote; la variedad, portainjerto, ha productivas y edad son del lote en la campaña.
 * - Códigos cortos: cultivo 3, fundo 2, variedad 3 caracteres. Si un lote cambia de código, el anterior se conserva
 *   para que la importación de Excel lo siga reconociendo.
 * Cada cambio deja su evento en el outbox y su registro en la bitácora, en la misma transacción.
 */
@ApplicationScoped
public class MaestroServicio {

    /** Quién, desde dónde y por qué canal (auditoría, Lineamiento de BD 2.7). origen = API | CARGA_MASIVA. */
    public record Auditor(String usuario, String ip, String origen) {
    }

    public static final UUID CASA_NO_DEFINIDA = UUID.fromString("019ac0a0-0000-7000-8000-000000000031");
    private static final Pattern COD_FUNDO = Pattern.compile("^[A-Z0-9]{2}$");
    private static final Pattern COD_VARIEDAD = Pattern.compile("^[A-Z0-9]{3}$");
    /** Color de la variedad (lista cerrada); vacío = "-". */
    public static final List<String> COLORES = List.of("", "ROJA", "VERDE", "NEGRA");

    @Inject
    Db db;
    @Inject
    Eventos eventos;
    @Inject
    Bitacora bitacora;

    // ------------------------------------------------------------------ utilidades

    private void eliminarLogico(String tabla, String p, String idCol, UUID id, Auditor a) {
        int n = db.ejecutar("UPDATE " + tabla + " SET " + p + "_bo_flg_eliminacion = TRUE, " + p + "_v_usuario_eliminacion = ?, "
                + p + "_dt_fecha_eliminacion = CURRENT_TIMESTAMP, " + p + "_v_usuario_modificacion = ?, " + p
                + "_dt_fecha_modificacion = CURRENT_TIMESTAMP, " + p + "_v_ip = ? WHERE " + idCol + " = ? AND " + p
                + "_bo_flg_eliminacion = FALSE", a.usuario(), a.usuario(), a.ip(), id);
        if (n == 0) {
            throw NegocioException.noEncontrado("El registro");
        }
    }

    private long contar(String sql, Object... p) {
        return ((Number) db.fila(sql, p).orElseThrow().get("n")).longValue();
    }

    private static String requerido(String v, String mensaje) {
        String s = Textos.limpio(v);
        if (s.isEmpty()) {
            throw NegocioException.invalido(mensaje);
        }
        return s;
    }

    private static String o(String nuevo, Object actual) {
        return nuevo == null ? (String) actual : nuevo;
    }

    /** Propone un código corto a partir del nombre: iniciales, luego letras del nombre, luego letra + dígitos. */
    static List<String> candidatosCodigo(String nombre, int largo) {
        String limpio = Textos.codigo(nombre).replace("_", " ").trim();
        String[] palabras = limpio.isEmpty() ? new String[]{"X"} : limpio.split("\\s+");
        String todo = limpio.replace(" ", "");
        if (todo.isEmpty()) {
            todo = "X";
        }
        Set<String> c = new LinkedHashSet<>();
        StringBuilder ini = new StringBuilder();
        for (String w : palabras) {
            ini.append(w.charAt(0));
        }
        String digitos = todo.replaceAll("[^0-9]", "");
        if (!digitos.isEmpty() && digitos.length() < largo) {
            c.add(ajustar(palabras[0].charAt(0) + digitos, largo, todo));
        }
        c.add(ajustar(ini.toString(), largo, todo));
        c.add(ajustar(palabras[0], largo, todo));
        String consonantes = todo.charAt(0) + todo.substring(1).replaceAll("[AEIOU]", "");
        c.add(ajustar(consonantes, largo, todo));
        for (int i = 1; i < todo.length() && c.size() < 12; i++) {
            c.add(ajustar(todo.charAt(0) + todo.substring(i), largo, todo));
        }
        for (int i = 1; i < 100; i++) {
            String num = String.valueOf(i);
            if (num.length() < largo) {
                c.add(todo.charAt(0) + "0".repeat(largo - 1 - num.length()) + num);
            }
        }
        return c.stream().filter(x -> x.length() == largo).toList();
    }

    private static String ajustar(String s, int largo, String relleno) {
        String r = (s + relleno + "XXXX").replaceAll("[^A-Z0-9]", "");
        return r.substring(0, Math.min(largo, r.length()));
    }

    // ------------------------------------------------------------------ cultivos (= unidades de negocio)

    public Map<String, Object> cultivo(String codigo) {
        return db.fila("""
                SELECT cul_ui_id_cultivo AS "id", cul_v_codigo AS "codigo", cul_v_nombre AS "nombre"
                FROM sch_catalogo.tm_cul_cultivo
                WHERE cul_v_codigo = ? AND cul_bo_flg_eliminacion = FALSE
                """, codigo == null ? "" : codigo.trim().toUpperCase()).orElseThrow(() -> NegocioException.invalido(
                "El cultivo '" + codigo + "' no existe. Usa UVA o ARA."));
    }

    public void actualizarCultivo(String codigo, String nombre, String unidadComercial, BigDecimal kgUnidad, String etiquetaSector, Auditor a) {
        Map<String, Object> cul = cultivo(codigo);
        UUID id = (UUID) cul.get("id");
        if (kgUnidad == null || kgUnidad.signum() <= 0) {
            throw NegocioException.invalido("Los kg por unidad comercial deben ser mayores a 0.");
        }
        Map<String, Object> antes = bitacora.foto("CULTIVO", id);
        db.ejecutar("""
                UPDATE sch_catalogo.tm_cul_cultivo SET cul_v_nombre = ?, cul_v_unidad_comercial = ?, cul_de_kg_unidad_comercial = ?,
                       cul_v_etiqueta_sector = ?, cul_v_usuario_modificacion = ?, cul_dt_fecha_modificacion = CURRENT_TIMESTAMP, cul_v_ip = ?
                WHERE cul_ui_id_cultivo = ?
                """, requerido(o(nombre, cul.get("nombre")), "Indica el nombre del cultivo."), requerido(unidadComercial, "Indica la unidad comercial."),
                kgUnidad, requerido(etiquetaSector, "Indica cómo se llama el sector."), a.usuario(), a.ip(), id);
        bitacora.modificado("CULTIVO", id, antes, a);
        db.filas("SELECT cam_ui_id_campania AS \"id\" FROM sch_campania.tm_cam_campania WHERE cam_ui_id_cultivo = ?", id)
                .forEach(c -> eventos.campania((UUID) c.get("id"), a.usuario(), a.ip()));
        eventos.lotesCampaniaDonde("fun.fun_ui_id_cultivo = ?", id, a.usuario(), a.ip());
    }

    // ------------------------------------------------------------------ casas genéticas

    public UUID casaGenetica(String codigo, String nombre, Auditor a) {
        String nom = requerido(nombre, "Indica el nombre de la casa genética.");
        Optional<UUID> porNombre = db.fila("""
                SELECT cge_ui_id_casa_genetica AS "id" FROM sch_catalogo.tm_cge_casa_genetica
                WHERE LOWER(cge_v_nombre) = LOWER(?) AND cge_bo_flg_eliminacion = FALSE
                """, nom).map(x -> (UUID) x.get("id"));
        if (porNombre.isPresent()) {
            return porNombre.get();
        }
        String cod = codigo == null || codigo.isBlank() ? null : Textos.codigo(codigo);
        if (cod == null) {
            for (String c : candidatosCodigo(nom, 3)) {
                if (contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_cge_casa_genetica WHERE cge_v_codigo = ? AND cge_bo_flg_eliminacion = FALSE", c) == 0) {
                    cod = c;
                    break;
                }
            }
        }
        validarCodigoCasa(cod, null);
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_catalogo.tm_cge_casa_genetica
                    (cge_ui_id_casa_genetica, cge_v_codigo, cge_v_nombre, cge_v_usuario_creacion, cge_v_usuario_modificacion, cge_v_ip)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, cod, nom, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("CASA_GENETICA", id, a);
        return id;
    }

    private void validarCodigoCasa(String cod, UUID id) {
        if (cod == null || cod.isEmpty() || cod.length() > 10) {
            throw NegocioException.invalido("El código de la casa genética debe tener entre 1 y 10 caracteres.");
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_cge_casa_genetica
                WHERE cge_v_codigo = ? AND (CAST(? AS uuid) IS NULL OR cge_ui_id_casa_genetica <> ?) AND cge_bo_flg_eliminacion = FALSE
                """, cod, id, id) > 0) {
            throw NegocioException.invalido("Ya existe otra casa genética con el código " + cod + ".");
        }
    }

    public void actualizarCasaGenetica(UUID id, String codigo, String nombre, Auditor a) {
        Map<String, Object> antes = bitacora.foto("CASA_GENETICA", id);
        if (antes.isEmpty()) {
            throw NegocioException.noEncontrado("La casa genética");
        }
        String cod = codigo == null || codigo.isBlank() ? (String) antes.get("codigo") : Textos.codigo(codigo);
        validarCodigoCasa(cod, id);
        db.ejecutar("""
                UPDATE sch_catalogo.tm_cge_casa_genetica SET cge_v_codigo = ?, cge_v_nombre = ?, cge_v_usuario_modificacion = ?,
                       cge_dt_fecha_modificacion = CURRENT_TIMESTAMP, cge_v_ip = ?
                WHERE cge_ui_id_casa_genetica = ?
                """, cod, requerido(o(nombre, antes.get("nombre")), "Indica el nombre."), a.usuario(), a.ip(), id);
        bitacora.modificado("CASA_GENETICA", id, antes, a);
    }

    public void eliminarCasaGenetica(UUID id, Auditor a) {
        if (CASA_NO_DEFINIDA.equals(id)) {
            throw NegocioException.invalido("'No definida' es el valor por defecto y no se elimina.");
        }
        long usos = contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_var_variedad WHERE var_ui_id_casa_genetica = ? AND var_bo_flg_eliminacion = FALSE", id);
        if (usos > 0) {
            throw NegocioException.invalido("No se puede eliminar: tiene " + usos + " variedades.");
        }
        Map<String, Object> antes = bitacora.foto("CASA_GENETICA", id);
        eliminarLogico("sch_catalogo.tm_cge_casa_genetica", "cge", "cge_ui_id_casa_genetica", id, a);
        bitacora.eliminado("CASA_GENETICA", id, antes, a);
    }

    // ------------------------------------------------------------------ variedades y alias

    private String codigoVariedadLibre(UUID cultivoId, String nombre, UUID excepto) {
        for (String c : candidatosCodigo(nombre, 3)) {
            if (contar("""
                    SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_var_variedad
                    WHERE var_ui_id_cultivo = ? AND var_v_codigo = ? AND (CAST(? AS uuid) IS NULL OR var_ui_id_variedad <> ?)
                      AND var_bo_flg_eliminacion = FALSE
                    """, cultivoId, c, excepto, excepto) == 0) {
                return c;
            }
        }
        throw NegocioException.invalido("No se pudo generar un código de 3 caracteres para " + nombre + ". Indícalo manualmente.");
    }

    /** Alta (o reuso) de variedad. Si no se indica código, se genera uno de 3 caracteres. */
    public UUID variedad(UUID cultivoId, String nombre, String codigo, Auditor a) {
        String nom = requerido(nombre, "La variedad necesita un nombre.");
        if (codigo != null && !codigo.isBlank()) {
            String cod = Textos.codigo(codigo);
            Optional<Map<String, Object>> ex = db.fila("""
                    SELECT var_ui_id_variedad AS "id" FROM sch_catalogo.tm_var_variedad
                    WHERE var_ui_id_cultivo = ? AND var_v_codigo = ? AND var_bo_flg_eliminacion = FALSE
                    """, cultivoId, cod);
            if (ex.isPresent()) {
                UUID id = (UUID) ex.get().get("id");
                actualizarVariedad(id, null, null, nom, null, null, a);
                return id;
            }
        }
        Optional<UUID> existente = variedadPorTexto(cultivoId, nom);
        if (existente.isPresent()) {
            return existente.get();
        }
        String cod = codigo == null || codigo.isBlank() ? codigoVariedadLibre(cultivoId, nom, null) : Textos.codigo(codigo);
        if (!COD_VARIEDAD.matcher(cod).matches()) {
            throw NegocioException.invalido("El código de la variedad debe tener 3 caracteres (letras o números), por ejemplo SGL.");
        }
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_catalogo.tm_var_variedad
                    (var_ui_id_variedad, var_ui_id_cultivo, var_v_codigo, var_v_nombre, var_ui_id_casa_genetica,
                     var_v_usuario_creacion, var_v_usuario_modificacion, var_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, cultivoId, cod, nom, CASA_NO_DEFINIDA, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("VARIEDAD", id, a);
        eventos.variedad(id, a.usuario(), a.ip());
        return id;
    }

    /** Edita cultivo, código (3 caracteres), nombre, color (#RRGGBB) y casa genética. null = sin cambio. */
    public void actualizarVariedad(UUID id, String cultivoCodigo, String codigo, String nombre, String color, UUID casaGeneticaId, Auditor a) {
        Map<String, Object> v = db.fila("""
                SELECT var_ui_id_cultivo AS "cultivo", var_v_codigo AS "codigo", var_v_nombre AS "nombre", var_v_color AS "color",
                       var_ui_id_casa_genetica AS "casa"
                FROM sch_catalogo.tm_var_variedad WHERE var_ui_id_variedad = ? AND var_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("La variedad"));
        UUID cul = cultivoCodigo == null || cultivoCodigo.isBlank() ? (UUID) v.get("cultivo") : (UUID) cultivo(cultivoCodigo).get("id");
        String cod = codigo == null || codigo.isBlank() ? (String) v.get("codigo") : Textos.codigo(codigo);
        String nom = nombre == null || nombre.isBlank() ? (String) v.get("nombre") : Textos.limpio(nombre);
        String col = color == null ? (String) v.get("color") : normalizarColor(color);
        UUID casa = casaGeneticaId == null ? (UUID) v.get("casa") : casaGeneticaId;
        if (!cod.equals(v.get("codigo")) && !COD_VARIEDAD.matcher(cod).matches()) {
            throw NegocioException.invalido("El código de la variedad debe tener 3 caracteres (letras o números), por ejemplo SGL.");
        }
        if (!COLORES.contains(col)) {
            throw NegocioException.invalido("El color debe ser Roja, Verde, Negra o '-'.");
        }
        if (!cul.equals(v.get("cultivo")) && usosVariedad(id) > 0) {
            throw NegocioException.invalido("No se puede cambiar el cultivo: la variedad está asignada a " + usosVariedad(id) + " lotes.");
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_var_variedad
                WHERE var_ui_id_cultivo = ? AND var_v_codigo = ? AND var_ui_id_variedad <> ? AND var_bo_flg_eliminacion = FALSE
                """, cul, cod, id) > 0) {
            throw NegocioException.invalido("Ya existe otra variedad con el código " + cod + " en ese cultivo.");
        }
        if (contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_cge_casa_genetica WHERE cge_ui_id_casa_genetica = ? AND cge_bo_flg_eliminacion = FALSE", casa) == 0) {
            throw NegocioException.noEncontrado("La casa genética");
        }
        Map<String, Object> antes = bitacora.foto("VARIEDAD", id);
        db.ejecutar("""
                UPDATE sch_catalogo.tm_var_variedad SET var_ui_id_cultivo = ?, var_v_codigo = ?, var_v_nombre = ?, var_v_color = ?,
                       var_ui_id_casa_genetica = ?, var_v_usuario_modificacion = ?, var_dt_fecha_modificacion = CURRENT_TIMESTAMP, var_v_ip = ?
                WHERE var_ui_id_variedad = ?
                """, cul, cod, nom, col, casa, a.usuario(), a.ip(), id);
        bitacora.modificado("VARIEDAD", id, antes, a);
        eventos.variedad(id, a.usuario(), a.ip());
        eventos.lotesCampaniaDonde("var.var_ui_id_variedad = ?", id, a.usuario(), a.ip());
    }

    /** Acepta "Roja", "ROJA", "rojo", "-" o vacío. */
    static String normalizarColor(String c) {
        String n = Textos.normalizar(c);
        if (n.isEmpty()) {
            return "";
        }
        if (n.startsWith("roj")) {
            return "ROJA";
        }
        if (n.startsWith("verd")) {
            return "VERDE";
        }
        if (n.startsWith("negr")) {
            return "NEGRA";
        }
        return c.trim().toUpperCase();
    }

    private long usosVariedad(UUID id) {
        return contar("""
                SELECT COUNT(1) AS "n" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_variedad = ? AND lca_bo_flg_eliminacion = FALSE
                """, id);
    }

    public void eliminarVariedad(UUID id, Auditor a) {
        long usos = usosVariedad(id);
        if (usos > 0) {
            throw NegocioException.invalido("No se puede eliminar: la variedad está asignada a " + usos + " lotes. Cámbialos primero.");
        }
        Map<String, Object> antes = bitacora.foto("VARIEDAD", id);
        eliminarLogico("sch_catalogo.tm_var_variedad", "var", "var_ui_id_variedad", id, a);
        db.filas("""
                SELECT ali_ui_id_alias AS "id" FROM sch_catalogo.tm_ali_alias
                WHERE ali_v_entidad = 'VARIEDAD' AND ali_ui_id_entidad = ? AND ali_bo_flg_eliminacion = FALSE
                """, id).forEach(x -> {
            UUID ali = (UUID) x.get("id");
            Map<String, Object> f = bitacora.foto("ALIAS", ali);
            eliminarLogico("sch_catalogo.tm_ali_alias", "ali", "ali_ui_id_alias", ali, a);
            bitacora.eliminado("ALIAS", ali, f, a);
        });
        bitacora.eliminado("VARIEDAD", id, antes, a);
        eventos.variedad(id, a.usuario(), a.ip());
    }

    /** Busca una variedad del cultivo por nombre, código o alias normalizado. */
    public Optional<UUID> variedadPorTexto(UUID cultivoId, String texto) {
        String n = Textos.normalizar(texto);
        if (n.isEmpty()) {
            return Optional.empty();
        }
        return db.fila("""
                SELECT var.var_ui_id_variedad AS "id"
                FROM sch_catalogo.tm_var_variedad var
                LEFT JOIN sch_catalogo.tm_ali_alias ali
                       ON ali.ali_v_entidad = 'VARIEDAD' AND ali.ali_ui_id_entidad = var.var_ui_id_variedad
                      AND ali.ali_bo_flg_eliminacion = FALSE
                WHERE var.var_ui_id_cultivo = ? AND var.var_bo_flg_eliminacion = FALSE
                  AND (LOWER(REGEXP_REPLACE(var.var_v_nombre, '[^A-Za-z0-9]', '', 'g')) = ?
                       OR LOWER(REGEXP_REPLACE(var.var_v_codigo, '[^A-Za-z0-9]', '', 'g')) = ?
                       OR ali.ali_v_valor_normalizado = ?)
                LIMIT 1
                """, cultivoId, n, n, n).map(f -> (UUID) f.get("id"));
    }

    public UUID alias(UUID variedadId, String valor, Auditor a) {
        String n = Textos.normalizar(valor);
        if (n.isEmpty()) {
            throw NegocioException.invalido("El alias no puede estar vacío.");
        }
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT ali_ui_id_alias AS "id", ali_ui_id_entidad AS "entidad" FROM sch_catalogo.tm_ali_alias
                WHERE ali_v_entidad = 'VARIEDAD' AND ali_v_valor_normalizado = ? AND ali_bo_flg_eliminacion = FALSE
                """, n);
        if (ex.isPresent()) {
            if (!variedadId.equals(ex.get().get("entidad"))) {
                throw NegocioException.invalido("El alias '" + valor + "' ya está asignado a otra variedad.");
            }
            return (UUID) ex.get().get("id");
        }
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_catalogo.tm_ali_alias
                    (ali_ui_id_alias, ali_v_entidad, ali_ui_id_entidad, ali_v_valor_origen, ali_v_valor_normalizado,
                     ali_v_usuario_creacion, ali_v_usuario_modificacion, ali_v_ip)
                VALUES (?, 'VARIEDAD', ?, ?, ?, ?, ?, ?)
                """, id, variedadId, Textos.limpio(valor), n, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("ALIAS", id, a);
        eventos.variedad(variedadId, a.usuario(), a.ip());
        return id;
    }

    public void actualizarAlias(UUID aliasId, UUID variedadId, String valor, Auditor a) {
        Map<String, Object> al = db.fila("""
                SELECT ali_ui_id_entidad AS "entidad", ali_v_valor_origen AS "valor" FROM sch_catalogo.tm_ali_alias
                WHERE ali_ui_id_alias = ? AND ali_bo_flg_eliminacion = FALSE
                """, aliasId).orElseThrow(() -> NegocioException.noEncontrado("El alias"));
        UUID var = variedadId == null ? (UUID) al.get("entidad") : variedadId;
        String val = valor == null || valor.isBlank() ? (String) al.get("valor") : Textos.limpio(valor);
        String n = Textos.normalizar(val);
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_ali_alias
                WHERE ali_v_entidad = 'VARIEDAD' AND ali_v_valor_normalizado = ? AND ali_ui_id_alias <> ? AND ali_bo_flg_eliminacion = FALSE
                """, n, aliasId) > 0) {
            throw NegocioException.invalido("El alias '" + val + "' ya existe para otra variedad.");
        }
        if (bitacora.foto("VARIEDAD", var).isEmpty()) {
            throw NegocioException.noEncontrado("La variedad");
        }
        Map<String, Object> antes = bitacora.foto("ALIAS", aliasId);
        db.ejecutar("""
                UPDATE sch_catalogo.tm_ali_alias SET ali_ui_id_entidad = ?, ali_v_valor_origen = ?, ali_v_valor_normalizado = ?,
                       ali_v_usuario_modificacion = ?, ali_dt_fecha_modificacion = CURRENT_TIMESTAMP, ali_v_ip = ?
                WHERE ali_ui_id_alias = ?
                """, var, val, n, a.usuario(), a.ip(), aliasId);
        bitacora.modificado("ALIAS", aliasId, antes, a);
        eventos.variedad(var, a.usuario(), a.ip());
        if (!var.equals(al.get("entidad"))) {
            eventos.variedad((UUID) al.get("entidad"), a.usuario(), a.ip());
        }
    }

    public void eliminarAlias(UUID aliasId, Auditor a) {
        Map<String, Object> al = db.fila("""
                SELECT ali_ui_id_entidad AS "entidad" FROM sch_catalogo.tm_ali_alias
                WHERE ali_ui_id_alias = ? AND ali_bo_flg_eliminacion = FALSE
                """, aliasId).orElseThrow(() -> NegocioException.noEncontrado("El alias"));
        Map<String, Object> antes = bitacora.foto("ALIAS", aliasId);
        eliminarLogico("sch_catalogo.tm_ali_alias", "ali", "ali_ui_id_alias", aliasId, a);
        bitacora.eliminado("ALIAS", aliasId, antes, a);
        eventos.variedad((UUID) al.get("entidad"), a.usuario(), a.ip());
    }

    // ------------------------------------------------------------------ portainjertos y sistemas

    private record Catalogo(String tabla, String p, String idCol, String entidad, String usoSql) {
        static Catalogo de(String t) {
            return switch (t) {
                case "por" -> new Catalogo("sch_catalogo.tm_por_portainjerto", "por", "por_ui_id_portainjerto", "PORTAINJERTO",
                        "SELECT COUNT(1) AS \"n\" FROM sch_campania.tm_lca_lote_campania WHERE lca_ui_id_portainjerto = ? AND lca_bo_flg_eliminacion = FALSE");
                case "sis" -> new Catalogo("sch_catalogo.tm_sis_sistema", "sis", "sis_ui_id_sistema", "SISTEMA",
                        "SELECT COUNT(1) AS \"n\" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_sistema = ? AND lot_bo_flg_eliminacion = FALSE");
                default -> throw new IllegalArgumentException(t);
            };
        }
    }

    /** Portainjerto o sistema por cultivo. tabla = "por" | "sis". Vacío = NO_APLICA. */
    public UUID catalogoSimple(String tabla, UUID cultivoId, String nombre, Auditor a) {
        Catalogo c = Catalogo.de(tabla);
        String nom = Textos.limpio(nombre);
        String cod = nom.isEmpty() ? "NO_APLICA" : Textos.codigo(nom);
        Optional<Map<String, Object>> ex = db.fila("SELECT " + c.idCol() + " AS \"id\" FROM " + c.tabla()
                + " WHERE " + c.p() + "_ui_id_cultivo = ? AND (" + c.p() + "_v_codigo = ? OR LOWER(" + c.p() + "_v_nombre) = LOWER(?)) AND "
                + c.p() + "_bo_flg_eliminacion = FALSE LIMIT 1", cultivoId, cod, nom.isEmpty() ? "No aplica" : nom);
        if (ex.isPresent()) {
            return (UUID) ex.get().get("id");
        }
        UUID id = UuidV7.nuevo();
        db.ejecutar("INSERT INTO " + c.tabla() + " (" + c.idCol() + ", " + c.p() + "_ui_id_cultivo, " + c.p() + "_v_codigo, "
                + c.p() + "_v_nombre, " + c.p() + "_v_usuario_creacion, " + c.p() + "_v_usuario_modificacion, " + c.p()
                + "_v_ip) VALUES (?, ?, ?, ?, ?, ?, ?)", id, cultivoId, cod, nom.isEmpty() ? "No aplica" : nom, a.usuario(), a.usuario(), a.ip());
        bitacora.creado(c.entidad(), id, a);
        return id;
    }

    public void actualizarCatalogo(String tabla, UUID id, String cultivoCodigo, String codigo, String nombre, Auditor a) {
        Catalogo c = Catalogo.de(tabla);
        Map<String, Object> x = db.fila("SELECT " + c.p() + "_ui_id_cultivo AS \"cultivo\", " + c.p() + "_v_codigo AS \"codigo\", " + c.p()
                + "_v_nombre AS \"nombre\" FROM " + c.tabla() + " WHERE " + c.idCol() + " = ? AND " + c.p() + "_bo_flg_eliminacion = FALSE", id)
                .orElseThrow(() -> NegocioException.noEncontrado("El registro"));
        UUID cul = cultivoCodigo == null || cultivoCodigo.isBlank() ? (UUID) x.get("cultivo") : (UUID) cultivo(cultivoCodigo).get("id");
        String cod = codigo == null || codigo.isBlank() ? (String) x.get("codigo") : Textos.codigo(codigo);
        String nom = nombre == null || nombre.isBlank() ? (String) x.get("nombre") : Textos.limpio(nombre);
        long usos = contar(c.usoSql(), id);
        if (!cul.equals(x.get("cultivo")) && usos > 0) {
            throw NegocioException.invalido("No se puede cambiar el cultivo: está asignado a " + usos + " lotes.");
        }
        if (contar("SELECT COUNT(1) AS \"n\" FROM " + c.tabla() + " WHERE " + c.p() + "_ui_id_cultivo = ? AND " + c.p() + "_v_codigo = ? AND "
                + c.idCol() + " <> ? AND " + c.p() + "_bo_flg_eliminacion = FALSE", cul, cod, id) > 0) {
            throw NegocioException.invalido("Ya existe otro registro con el código " + cod + " en ese cultivo.");
        }
        Map<String, Object> antes = bitacora.foto(c.entidad(), id);
        db.ejecutar("UPDATE " + c.tabla() + " SET " + c.p() + "_ui_id_cultivo = ?, " + c.p() + "_v_codigo = ?, " + c.p() + "_v_nombre = ?, "
                + c.p() + "_v_usuario_modificacion = ?, " + c.p() + "_dt_fecha_modificacion = CURRENT_TIMESTAMP, " + c.p() + "_v_ip = ? WHERE "
                + c.idCol() + " = ?", cul, cod, nom, a.usuario(), a.ip(), id);
        bitacora.modificado(c.entidad(), id, antes, a);
    }

    public void eliminarCatalogo(String tabla, UUID id, Auditor a) {
        Catalogo c = Catalogo.de(tabla);
        long usos = contar(c.usoSql(), id);
        if (usos > 0) {
            throw NegocioException.invalido("No se puede eliminar: está asignado a " + usos + " lotes.");
        }
        Map<String, Object> antes = bitacora.foto(c.entidad(), id);
        if ("NO_APLICA".equals(antes.get("codigo"))) {
            throw NegocioException.invalido("NO_APLICA es el valor por defecto del cultivo y no se elimina.");
        }
        eliminarLogico(c.tabla(), c.p(), c.idCol(), id, a);
        bitacora.eliminado(c.entidad(), id, antes, a);
    }

    private UUID cultivoDeFundo(UUID fundoId) {
        return (UUID) db.fila("SELECT fun_ui_id_cultivo AS \"c\" FROM sch_organizacion.tm_fun_fundo WHERE fun_ui_id_fundo = ? AND fun_bo_flg_eliminacion = FALSE", fundoId)
                .orElseThrow(() -> NegocioException.noEncontrado("El fundo")).get("c");
    }

    // ------------------------------------------------------------------ fundos

    private String validarCodigoFundo(UUID cultivoId, String cod, UUID excepto) {
        if (!COD_FUNDO.matcher(cod).matches()) {
            throw NegocioException.invalido("El código del fundo debe tener 2 caracteres (letras o números), por ejemplo CH.");
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_fun_fundo
                WHERE fun_ui_id_cultivo = ? AND fun_v_codigo = ? AND (CAST(? AS uuid) IS NULL OR fun_ui_id_fundo <> ?) AND fun_bo_flg_eliminacion = FALSE
                """, cultivoId, cod, excepto, excepto) > 0) {
            throw NegocioException.invalido("Ya existe otro fundo con el código " + cod + " en ese cultivo.");
        }
        return cod;
    }

    /** Alta (o reuso) de fundo en un cultivo. Busca por código o por nombre; si no hay código, genera uno de 2 caracteres. */
    public UUID fundo(UUID cultivoId, String codigo, String nombre, Auditor a) {
        String nom = Textos.limpio(nombre);
        String cod = codigo == null || codigo.isBlank() ? null : Textos.codigo(codigo);
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT fun_ui_id_fundo AS "id" FROM sch_organizacion.tm_fun_fundo
                WHERE fun_ui_id_cultivo = ? AND (fun_v_codigo = ? OR LOWER(fun_v_nombre) = LOWER(?)) AND fun_bo_flg_eliminacion = FALSE
                ORDER BY CASE WHEN fun_v_codigo = ? THEN 0 ELSE 1 END LIMIT 1
                """, cultivoId, cod == null ? "" : cod, nom, cod == null ? "" : cod);
        UUID id;
        if (ex.isPresent()) {
            id = (UUID) ex.get().get("id");
            actualizarFundo(id, null, cod, nom.isEmpty() ? null : nom, a);
        } else {
            if (nom.isEmpty() && cod == null) {
                throw NegocioException.invalido("El fundo necesita código o nombre.");
            }
            if (cod == null) {
                cod = candidatosCodigo(nom, 2).stream().filter(c -> contar("""
                        SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_fun_fundo WHERE fun_ui_id_cultivo = ? AND fun_v_codigo = ? AND fun_bo_flg_eliminacion = FALSE
                        """, cultivoId, c) == 0).findFirst().orElseThrow(() -> NegocioException.invalido("Indica el código del fundo " + nom + "."));
            }
            validarCodigoFundo(cultivoId, cod, null);
            id = UuidV7.nuevo();
            db.ejecutar("""
                    INSERT INTO sch_organizacion.tm_fun_fundo
                        (fun_ui_id_fundo, fun_ui_id_cultivo, fun_v_codigo, fun_v_nombre, fun_v_usuario_creacion, fun_v_usuario_modificacion, fun_v_ip)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, id, cultivoId, cod, nom.isEmpty() ? cod : nom, a.usuario(), a.usuario(), a.ip());
            bitacora.creado("FUNDO", id, a);
        }
        sector(id, "GENERAL", "", a);
        return id;
    }

    /** Edita cultivo, código y nombre. El cultivo solo cambia si el fundo no tiene lotes. null = sin cambio. */
    public void actualizarFundo(UUID id, String cultivoCodigo, String codigo, String nombre, Auditor a) {
        Map<String, Object> f = db.fila("""
                SELECT fun_ui_id_cultivo AS "cultivo", fun_v_codigo AS "codigo", fun_v_nombre AS "nombre" FROM sch_organizacion.tm_fun_fundo
                WHERE fun_ui_id_fundo = ? AND fun_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El fundo"));
        UUID cul = cultivoCodigo == null || cultivoCodigo.isBlank() ? (UUID) f.get("cultivo") : (UUID) cultivo(cultivoCodigo).get("id");
        String cod = codigo == null || codigo.isBlank() ? (String) f.get("codigo") : Textos.codigo(codigo);
        String nom = nombre == null || nombre.isBlank() ? (String) f.get("nombre") : Textos.limpio(nombre);
        if (!cul.equals(f.get("cultivo"))) {
            long lotes = contar("SELECT COUNT(1) AS \"n\" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_fundo = ? AND lot_bo_flg_eliminacion = FALSE", id);
            if (lotes > 0) {
                throw NegocioException.invalido("No se puede cambiar el cultivo: el fundo tiene " + lotes + " lotes.");
            }
        }
        if (!cod.equals(f.get("codigo")) || !cul.equals(f.get("cultivo"))) {
            validarCodigoFundo(cul, cod, id);
        }
        Map<String, Object> antes = bitacora.foto("FUNDO", id);
        db.ejecutar("""
                UPDATE sch_organizacion.tm_fun_fundo SET fun_ui_id_cultivo = ?, fun_v_codigo = ?, fun_v_nombre = ?,
                       fun_v_usuario_modificacion = ?, fun_dt_fecha_modificacion = CURRENT_TIMESTAMP, fun_v_ip = ?
                WHERE fun_ui_id_fundo = ?
                """, cul, cod, nom, a.usuario(), a.ip(), id);
        bitacora.modificado("FUNDO", id, antes, a);
        eventos.lotesCampaniaDonde("fun.fun_ui_id_fundo = ?", id, a.usuario(), a.ip());
    }

    public void eliminarFundo(UUID id, Auditor a) {
        long lotes = contar("""
                SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_fundo = ? AND lot_bo_flg_eliminacion = FALSE
                """, id);
        if (lotes > 0) {
            throw NegocioException.invalido("No se puede eliminar: el fundo tiene " + lotes + " lotes. Elimínalos o muévelos primero.");
        }
        Map<String, Object> antes = bitacora.foto("FUNDO", id);
        db.filas("""
                SELECT sec_ui_id_sector AS "id" FROM sch_organizacion.tm_sec_sector WHERE sec_ui_id_fundo = ? AND sec_bo_flg_eliminacion = FALSE
                """, id).forEach(s -> {
            UUID sec = (UUID) s.get("id");
            Map<String, Object> f = bitacora.foto("SECTOR", sec);
            eliminarLogico("sch_organizacion.tm_sec_sector", "sec", "sec_ui_id_sector", sec, a);
            bitacora.eliminado("SECTOR", sec, f, a);
        });
        eliminarLogico("sch_organizacion.tm_fun_fundo", "fun", "fun_ui_id_fundo", id, a);
        bitacora.eliminado("FUNDO", id, antes, a);
    }

    // ------------------------------------------------------------------ polígonos (lote y fundo)

    /** entidad = "LOTE" | "FUNDO". poligono = null para quitarlo. */
    public void poligono(String entidad, UUID id, Poligonos.Poligono poligono, String archivo, Auditor a) {
        String t = "LOTE".equals(entidad) ? "sch_organizacion.tm_lot_lote" : "sch_organizacion.tm_fun_fundo";
        String p = "LOTE".equals(entidad) ? "lot" : "fun";
        String idCol = "LOTE".equals(entidad) ? "lot_ui_id_lote" : "fun_ui_id_fundo";
        Map<String, Object> antes = bitacora.foto(entidad, id);
        if (antes.isEmpty()) {
            throw NegocioException.noEncontrado("LOTE".equals(entidad) ? "El lote" : "El fundo");
        }
        Object geo = poligono == null ? Map.of() : poligono.geojson();
        BigDecimal area = poligono == null ? BigDecimal.ZERO : BigDecimal.valueOf(poligono.areaHa()).setScale(4, RoundingMode.HALF_UP);
        String nombre = poligono == null ? "" : (archivo == null ? "" : archivo.length() > 255 ? archivo.substring(0, 255) : archivo);
        db.ejecutar("UPDATE " + t + " SET " + p + "_js_poligono = CAST(? AS jsonb), " + p + "_de_area_poligono_ha = ?, " + p
                + "_v_poligono_archivo = ?, " + p + "_v_usuario_modificacion = ?, " + p + "_dt_fecha_modificacion = CURRENT_TIMESTAMP, "
                + p + "_v_ip = ? WHERE " + idCol + " = ?", db.json(geo), area, nombre, a.usuario(), a.ip(), id);
        bitacora.modificado(entidad, id, antes, a);
    }

    // ------------------------------------------------------------------ sectores

    public UUID sector(UUID fundoId, String codigo, String nombre, Auditor a) {
        String cod = codigo == null || codigo.isBlank() ? "GENERAL" : Textos.codigo(codigo);
        String nom = Textos.limpio(nombre);
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT sec_ui_id_sector AS "id" FROM sch_organizacion.tm_sec_sector
                WHERE sec_ui_id_fundo = ? AND sec_v_codigo = ? AND sec_bo_flg_eliminacion = FALSE
                """, fundoId, cod);
        if (ex.isPresent()) {
            UUID id = (UUID) ex.get().get("id");
            if (!nom.isEmpty()) {
                actualizarSector(id, null, null, nom, a);
            }
            return id;
        }
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_organizacion.tm_sec_sector
                    (sec_ui_id_sector, sec_ui_id_fundo, sec_v_codigo, sec_v_nombre, sec_v_usuario_creacion, sec_v_usuario_modificacion, sec_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, fundoId, cod, nom.isEmpty() ? (cod.equals("GENERAL") ? "General" : cod) : nom, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("SECTOR", id, a);
        return id;
    }

    /** Edita fundo, código y nombre. Mover el sector a otro fundo (mismo cultivo) mueve también sus lotes. */
    public void actualizarSector(UUID id, UUID fundoId, String codigo, String nombre, Auditor a) {
        Map<String, Object> s = db.fila("""
                SELECT sec.sec_ui_id_fundo AS "fundo", sec.sec_v_codigo AS "codigo", sec.sec_v_nombre AS "nombre", fun.fun_ui_id_cultivo AS "cultivo"
                FROM sch_organizacion.tm_sec_sector sec JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = sec.sec_ui_id_fundo
                WHERE sec.sec_ui_id_sector = ? AND sec.sec_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El sector"));
        UUID fun = fundoId == null ? (UUID) s.get("fundo") : fundoId;
        String cod = codigo == null || codigo.isBlank() ? (String) s.get("codigo") : Textos.codigo(codigo);
        String nom = nombre == null || nombre.isBlank() ? (String) s.get("nombre") : Textos.limpio(nombre);
        if ("GENERAL".equals(s.get("codigo")) && (!cod.equals("GENERAL") || !fun.equals(s.get("fundo")))) {
            throw NegocioException.invalido("El sector GENERAL es el sector por defecto del fundo: solo se puede cambiar su nombre.");
        }
        boolean mueve = !fun.equals(s.get("fundo"));
        if (mueve) {
            if (!cultivoDeFundo(fun).equals(s.get("cultivo"))) {
                throw NegocioException.invalido("Solo se puede mover el sector a un fundo del mismo cultivo.");
            }
            List<Map<String, Object>> choques = db.filas("""
                    SELECT a.lot_v_codigo AS "codigo" FROM sch_organizacion.tm_lot_lote a
                    JOIN sch_organizacion.tm_lot_lote b ON b.lot_v_codigo = a.lot_v_codigo AND b.lot_ui_id_fundo = ? AND b.lot_bo_flg_eliminacion = FALSE
                    WHERE a.lot_ui_id_sector = ? AND a.lot_bo_flg_eliminacion = FALSE
                    """, fun, id);
            if (!choques.isEmpty()) {
                throw NegocioException.invalido("No se puede mover: el fundo destino ya tiene lotes con código "
                        + String.join(", ", choques.stream().map(x -> (String) x.get("codigo")).toList()) + ".");
            }
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_sec_sector
                WHERE sec_ui_id_fundo = ? AND sec_v_codigo = ? AND sec_ui_id_sector <> ? AND sec_bo_flg_eliminacion = FALSE
                """, fun, cod, id) > 0) {
            throw NegocioException.invalido("Ya existe otro sector " + cod + " en ese fundo.");
        }
        Map<String, Object> antes = bitacora.foto("SECTOR", id);
        db.ejecutar("""
                UPDATE sch_organizacion.tm_sec_sector SET sec_ui_id_fundo = ?, sec_v_codigo = ?, sec_v_nombre = ?,
                       sec_v_usuario_modificacion = ?, sec_dt_fecha_modificacion = CURRENT_TIMESTAMP, sec_v_ip = ?
                WHERE sec_ui_id_sector = ?
                """, fun, cod, nom, a.usuario(), a.ip(), id);
        bitacora.modificado("SECTOR", id, antes, a);
        if (mueve) {
            for (Map<String, Object> l : db.filas("SELECT lot_ui_id_lote AS \"id\" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_sector = ? AND lot_bo_flg_eliminacion = FALSE", id)) {
                UUID lot = (UUID) l.get("id");
                Map<String, Object> la = bitacora.foto("LOTE", lot);
                db.ejecutar("""
                        UPDATE sch_organizacion.tm_lot_lote SET lot_ui_id_fundo = ?, lot_v_usuario_modificacion = ?,
                               lot_dt_fecha_modificacion = CURRENT_TIMESTAMP, lot_v_ip = ?
                        WHERE lot_ui_id_lote = ?
                        """, fun, a.usuario(), a.ip(), lot);
                bitacora.modificado("LOTE", lot, la, a);
            }
        }
        eventos.lotesCampaniaDonde("sec.sec_ui_id_sector = ?", id, a.usuario(), a.ip());
    }

    public void eliminarSector(UUID id, Auditor a) {
        Map<String, Object> antes = bitacora.foto("SECTOR", id);
        if ("GENERAL".equals(antes.get("codigo"))) {
            throw NegocioException.invalido("El sector GENERAL no se elimina: es el sector por defecto del fundo.");
        }
        long lotes = contar("""
                SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_sector = ? AND lot_bo_flg_eliminacion = FALSE
                """, id);
        if (lotes > 0) {
            throw NegocioException.invalido("No se puede eliminar: el sector tiene " + lotes + " lotes. Muévelos a otro sector primero.");
        }
        eliminarLogico("sch_organizacion.tm_sec_sector", "sec", "sec_ui_id_sector", id, a);
        bitacora.eliminado("SECTOR", id, antes, a);
    }

    // ------------------------------------------------------------------ lotes

    /** Alta (o reuso por código) de lote físico. Los demás campos se editan con {@link #actualizarLote}. */
    public UUID lote(UUID fundoId, UUID sectorId, String codigo, BigDecimal haTotalesExcel, Auditor a) {
        BigDecimal haTotales = hectareas(haTotalesExcel);
        String cod = Textos.limpio(codigo).toUpperCase();
        if (cod.isEmpty()) {
            throw NegocioException.invalido("El lote necesita un código.");
        }
        validarArea(cod, haTotales);
        validarSectorDeFundo(fundoId, sectorId);
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT lot_ui_id_lote AS "id" FROM sch_organizacion.tm_lot_lote
                WHERE lot_ui_id_fundo = ? AND lot_v_codigo = ? AND lot_bo_flg_eliminacion = FALSE
                """, fundoId, cod);
        if (ex.isPresent()) {
            UUID id = (UUID) ex.get().get("id");
            actualizarLote(id, new CambioLote(null, null, sectorId, haTotales, null, null, null, null), a);
            return id;
        }
        UUID sis = catalogoSimple("sis", cultivoDeFundo(fundoId), "", a);
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_organizacion.tm_lot_lote
                    (lot_ui_id_lote, lot_ui_id_fundo, lot_ui_id_sector, lot_ui_id_sistema, lot_v_codigo, lot_de_area_ha,
                     lot_v_usuario_creacion, lot_v_usuario_modificacion, lot_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, fundoId, sectorId, sis, cod, haTotales, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("LOTE", id, a);
        return id;
    }

    public record CambioLote(UUID fundoId, String codigo, UUID sectorId, BigDecimal haTotales, LocalDate fechaPlantacion, Boolean activo,
                             UUID sistemaId, String centroCosto) {
    }

    /**
     * Edición del lote físico: fundo (mismo cultivo), sector, código, ha totales, plantación, activo, sistema y centro de costo.
     * Si cambia el código, el anterior queda en lot_js_codigos_anteriores para que la importación lo siga reconociendo.
     */
    public void actualizarLote(UUID id, CambioLote c, Auditor a) {
        Map<String, Object> lot = db.fila("""
                SELECT lot_ui_id_fundo AS "fundo", lot_v_codigo AS "codigo", lot_ui_id_sector AS "sector", lot_de_area_ha AS "area",
                       lot_d_fecha_plantacion AS "plantacion", lot_bo_flg_activo AS "activo", lot_ui_id_sistema AS "sistema",
                       lot_v_centro_costo AS "cc", lot_js_codigos_anteriores AS "anteriores"
                FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_lote = ? AND lot_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El lote"));
        UUID fundoActual = (UUID) lot.get("fundo");
        UUID fundo = c.fundoId() == null ? fundoActual : c.fundoId();
        UUID cultivo = cultivoDeFundo(fundoActual);
        if (!fundo.equals(fundoActual)) {
            if (!cultivoDeFundo(fundo).equals(cultivo)) {
                throw NegocioException.invalido("Solo se puede mover el lote a un fundo del mismo cultivo.");
            }
            if (c.sectorId() == null) {
                throw NegocioException.invalido("Al cambiar de fundo indica el sector de destino.");
            }
        }
        String anterior = (String) lot.get("codigo");
        String cod = c.codigo() == null ? anterior : Textos.limpio(c.codigo()).toUpperCase();
        if (cod.isEmpty()) {
            throw NegocioException.invalido("El lote necesita un código.");
        }
        if ((!cod.equals(anterior) || !fundo.equals(fundoActual)) && contar("""
                SELECT COUNT(1) AS "n" FROM sch_organizacion.tm_lot_lote
                WHERE lot_ui_id_fundo = ? AND lot_v_codigo = ? AND lot_ui_id_lote <> ? AND lot_bo_flg_eliminacion = FALSE
                """, fundo, cod, id) > 0) {
            throw NegocioException.invalido("Ya existe otro lote " + cod + " en ese fundo.");
        }
        UUID sector = c.sectorId() == null ? (UUID) lot.get("sector") : c.sectorId();
        validarSectorDeFundo(fundo, sector);
        BigDecimal area = c.haTotales() == null ? (BigDecimal) lot.get("area") : hectareas(c.haTotales());
        validarArea(cod, area);
        BigDecimal maxProd = (BigDecimal) db.fila("""
                SELECT COALESCE(MAX(lca_de_area_productiva_ha), 0) AS "m" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_lote = ? AND lca_bo_flg_eliminacion = FALSE
                """, id).get().get("m");
        if (maxProd.compareTo(area) > 0) {
            throw NegocioException.invalido("Las ha totales (" + area.stripTrailingZeros().toPlainString() + ") no pueden ser menores que las ha productivas ("
                    + maxProd.stripTrailingZeros().toPlainString() + ") de una campaña.");
        }
        UUID sistema = c.sistemaId() == null ? (UUID) lot.get("sistema") : c.sistemaId();
        if (contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_sis_sistema WHERE sis_ui_id_sistema = ? AND sis_ui_id_cultivo = ? AND sis_bo_flg_eliminacion = FALSE",
                sistema, cultivo) == 0) {
            throw NegocioException.invalido("El sistema no existe o no pertenece al cultivo del lote.");
        }
        String cc = c.centroCosto() == null ? (String) lot.get("cc") : Textos.limpio(c.centroCosto());
        if (cc.length() > 30) {
            throw NegocioException.invalido("El centro de costo admite hasta 30 caracteres.");
        }
        LocalDate plant = c.fechaPlantacion() == null ? (LocalDate) lot.get("plantacion") : c.fechaPlantacion();
        boolean activo = c.activo() == null ? (Boolean) lot.get("activo") : c.activo();
        List<String> anteriores = new ArrayList<>();
        if (lot.get("anteriores") instanceof JsonNode n) {
            n.forEach(x -> anteriores.add(x.asText()));
        }
        if (!cod.equals(anterior) && !anteriores.contains(anterior)) {
            anteriores.add(anterior);
        }
        anteriores.remove(cod);
        Map<String, Object> antes = bitacora.foto("LOTE", id);
        db.ejecutar("""
                UPDATE sch_organizacion.tm_lot_lote SET lot_ui_id_fundo = ?, lot_v_codigo = ?, lot_ui_id_sector = ?, lot_de_area_ha = ?,
                       lot_d_fecha_plantacion = ?, lot_bo_flg_activo = ?, lot_ui_id_sistema = ?, lot_v_centro_costo = ?,
                       lot_js_codigos_anteriores = CAST(? AS jsonb), lot_v_usuario_modificacion = ?,
                       lot_dt_fecha_modificacion = CURRENT_TIMESTAMP, lot_v_ip = ?
                WHERE lot_ui_id_lote = ?
                """, fundo, cod, sector, area, plant, activo, sistema, cc, db.json(anteriores), a.usuario(), a.ip(), id);
        bitacora.modificado("LOTE", id, antes, a);
        eventos.lotesCampaniaDonde("lot.lot_ui_id_lote = ?", id, a.usuario(), a.ip());
    }

    /** Agrega códigos anteriores (ej. desde la carga masiva) sin cambiar el código actual. */
    public void agregarCodigosAnteriores(UUID id, List<String> codigos, Auditor a) {
        Map<String, Object> lot = db.fila("SELECT lot_v_codigo AS \"c\", lot_js_codigos_anteriores AS \"ant\" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_lote = ?", id).orElseThrow();
        List<String> ant = new ArrayList<>();
        if (lot.get("ant") instanceof JsonNode n) {
            n.forEach(x -> ant.add(x.asText()));
        }
        boolean cambia = false;
        for (String c : codigos) {
            String x = Textos.limpio(c).toUpperCase();
            if (!x.isEmpty() && !x.equals(lot.get("c")) && !ant.contains(x)) {
                ant.add(x);
                cambia = true;
            }
        }
        if (!cambia) {
            return;
        }
        Map<String, Object> antes = bitacora.foto("LOTE", id);
        db.ejecutar("""
                UPDATE sch_organizacion.tm_lot_lote SET lot_js_codigos_anteriores = CAST(? AS jsonb), lot_v_usuario_modificacion = ?,
                       lot_dt_fecha_modificacion = CURRENT_TIMESTAMP, lot_v_ip = ?
                WHERE lot_ui_id_lote = ?
                """, db.json(ant), a.usuario(), a.ip(), id);
        bitacora.modificado("LOTE", id, antes, a);
        eventos.lotesCampaniaDonde("lot.lot_ui_id_lote = ?", id, a.usuario(), a.ip());
    }

    /** Hectáreas a la escala de la base (NUMERIC(10,4)) para que validar y guardar usen el mismo valor. */
    private static BigDecimal hectareas(BigDecimal v) {
        return v == null ? null : v.setScale(4, RoundingMode.HALF_UP);
    }

    private static void validarArea(String lote, BigDecimal area) {
        if (area == null || area.signum() <= 0) {
            throw NegocioException.invalido("El lote " + lote + " necesita hectáreas totales mayores a 0.");
        }
    }

    private void validarSectorDeFundo(UUID fundoId, UUID sectorId) {
        Map<String, Object> sec = db.fila("""
                SELECT sec_ui_id_fundo AS "fundo" FROM sch_organizacion.tm_sec_sector
                WHERE sec_ui_id_sector = ? AND sec_bo_flg_eliminacion = FALSE
                """, sectorId).orElseThrow(() -> NegocioException.noEncontrado("El sector"));
        if (!fundoId.equals(sec.get("fundo"))) {
            throw NegocioException.invalido("El sector no pertenece al fundo del lote.");
        }
    }

    // ------------------------------------------------------------------ campañas

    public UUID campania(UUID cultivoId, String codigo, String nombre, LocalDate inicio, LocalDate fin, Auditor a) {
        String cod = Textos.limpio(codigo);
        if (cod.isEmpty() || inicio == null || fin == null) {
            throw NegocioException.invalido("La campaña necesita código, fecha de inicio y fecha de fin.");
        }
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT cam_ui_id_campania AS "id", cam_v_estado AS "estado" FROM sch_campania.tm_cam_campania
                WHERE cam_ui_id_cultivo = ? AND cam_v_codigo = ? AND cam_bo_flg_eliminacion = FALSE
                """, cultivoId, cod);
        String nom = Textos.limpio(nombre).isEmpty() ? "Campaña " + cod : Textos.limpio(nombre);
        if (ex.isPresent()) {
            UUID id = (UUID) ex.get().get("id");
            actualizarCampania(id, null, null, Textos.limpio(nombre).isEmpty() ? null : nom, inicio, fin, (String) ex.get().get("estado"), a);
            return id;
        }
        validarFechas(cod, inicio, fin);
        UUID id = UuidV7.nuevo();
        db.ejecutar("""
                INSERT INTO sch_campania.tm_cam_campania
                    (cam_ui_id_campania, cam_ui_id_cultivo, cam_v_codigo, cam_v_nombre, cam_d_fecha_inicio, cam_d_fecha_fin,
                     cam_v_usuario_creacion, cam_v_usuario_modificacion, cam_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, cultivoId, cod, nom, inicio, fin, a.usuario(), a.usuario(), a.ip());
        bitacora.creado("CAMPANIA", id, a);
        eventos.campania(id, a.usuario(), a.ip());
        return id;
    }

    /** Edita todos los campos. El cultivo solo cambia si la campaña no tiene lotes. null = sin cambio. */
    public void actualizarCampania(UUID id, String cultivoCodigo, String codigo, String nombre, LocalDate inicio, LocalDate fin,
                                   String estado, Auditor a) {
        Map<String, Object> cam = db.fila("""
                SELECT cam_v_codigo AS "codigo", cam_v_nombre AS "nombre", cam_d_fecha_inicio AS "ini", cam_d_fecha_fin AS "fin",
                       cam_v_estado AS "estado", cam_ui_id_cultivo AS "cultivo"
                FROM sch_campania.tm_cam_campania WHERE cam_ui_id_campania = ? AND cam_bo_flg_eliminacion = FALSE
                """, id).orElseThrow(() -> NegocioException.noEncontrado("La campaña"));
        UUID cul = cultivoCodigo == null || cultivoCodigo.isBlank() ? (UUID) cam.get("cultivo") : (UUID) cultivo(cultivoCodigo).get("id");
        String cod = codigo == null || codigo.isBlank() ? (String) cam.get("codigo") : Textos.limpio(codigo);
        if (!cul.equals(cam.get("cultivo"))) {
            long lotes = contar("SELECT COUNT(1) AS \"n\" FROM sch_campania.tm_lca_lote_campania WHERE lca_ui_id_campania = ? AND lca_bo_flg_eliminacion = FALSE", id);
            if (lotes > 0) {
                throw NegocioException.invalido("No se puede cambiar el cultivo: la campaña tiene " + lotes + " lotes.");
            }
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_campania.tm_cam_campania
                WHERE cam_ui_id_cultivo = ? AND cam_v_codigo = ? AND cam_ui_id_campania <> ? AND cam_bo_flg_eliminacion = FALSE
                """, cul, cod, id) > 0) {
            throw NegocioException.invalido("Ya existe la campaña " + cod + " para ese cultivo.");
        }
        String nom = nombre == null || nombre.isBlank() ? (String) cam.get("nombre") : Textos.limpio(nombre);
        LocalDate ini = inicio == null ? (LocalDate) cam.get("ini") : inicio;
        LocalDate f = fin == null ? (LocalDate) cam.get("fin") : fin;
        String est = estado == null || estado.isBlank() ? (String) cam.get("estado") : estado.trim().toUpperCase();
        if (!List.of("ABIERTA", "CERRADA").contains(est)) {
            throw NegocioException.invalido("El estado de la campaña debe ser ABIERTA o CERRADA.");
        }
        validarFechas(cod, ini, f);
        Map<String, Object> antes = bitacora.foto("CAMPANIA", id);
        db.ejecutar("""
                UPDATE sch_campania.tm_cam_campania SET cam_ui_id_cultivo = ?, cam_v_codigo = ?, cam_v_nombre = ?,
                       cam_d_fecha_inicio = ?, cam_d_fecha_fin = ?, cam_v_estado = ?,
                       cam_v_usuario_modificacion = ?, cam_dt_fecha_modificacion = CURRENT_TIMESTAMP, cam_v_ip = ?
                WHERE cam_ui_id_campania = ?
                """, cul, cod, nom, ini, f, est, a.usuario(), a.ip(), id);
        bitacora.modificado("CAMPANIA", id, antes, a);
        eventos.campania(id, a.usuario(), a.ip());
    }

    private static void validarFechas(String cod, LocalDate ini, LocalDate fin) {
        if (!fin.isAfter(ini)) {
            throw NegocioException.invalido("La fecha de fin de la campaña " + cod + " debe ser posterior a la de inicio.");
        }
    }

    private void validarCampaniaAbierta(UUID campaniaId) {
        String est = (String) db.fila("""
                SELECT cam_v_estado AS "e" FROM sch_campania.tm_cam_campania WHERE cam_ui_id_campania = ? AND cam_bo_flg_eliminacion = FALSE
                """, campaniaId).orElseThrow(() -> NegocioException.noEncontrado("La campaña")).get("e");
        if ("CERRADA".equals(est)) {
            throw NegocioException.invalido("La campaña está cerrada: reábrela para modificar sus lotes.");
        }
    }

    // ------------------------------------------------------------------ lote por campaña

    public record ConfigLote(UUID variedadId, UUID portainjertoId, BigDecimal haProductivas,
                             Integer plantasTotales, Integer anioProductivo, String estadoProductivo) {
    }

    public UUID loteCampania(UUID loteId, UUID campaniaId, ConfigLote c, Auditor a) {
        validarCampaniaAbierta(campaniaId);
        UUID cultivo = (UUID) db.fila("SELECT cam_ui_id_cultivo AS \"cultivo\" FROM sch_campania.tm_cam_campania WHERE cam_ui_id_campania = ?", campaniaId)
                .orElseThrow().get("cultivo");
        Map<String, Object> lot = db.fila("""
                SELECT lot.lot_de_area_ha AS "area", fun.fun_ui_id_cultivo AS "cultivo" FROM sch_organizacion.tm_lot_lote lot
                JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
                WHERE lot.lot_ui_id_lote = ? AND lot.lot_bo_flg_eliminacion = FALSE
                """, loteId).orElseThrow(() -> NegocioException.noEncontrado("El lote"));
        if (!cultivo.equals(lot.get("cultivo"))) {
            throw NegocioException.invalido("El lote pertenece a un fundo de otro cultivo que la campaña.");
        }
        Map<String, Object> var = db.fila("""
                SELECT var_ui_id_cultivo AS "cultivo" FROM sch_catalogo.tm_var_variedad
                WHERE var_ui_id_variedad = ? AND var_bo_flg_eliminacion = FALSE
                """, c.variedadId()).orElseThrow(() -> NegocioException.noEncontrado("La variedad"));
        if (!cultivo.equals(var.get("cultivo"))) {
            throw NegocioException.invalido("La variedad no pertenece al cultivo de la campaña.");
        }
        UUID por = c.portainjertoId() != null ? c.portainjertoId() : catalogoSimple("por", cultivo, "", a);
        BigDecimal total = (BigDecimal) lot.get("area");
        Optional<Map<String, Object>> previo = db.fila("""
                SELECT lca_de_area_productiva_ha AS "p" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_lote = ? AND lca_ui_id_campania = ? AND lca_bo_flg_eliminacion = FALSE
                """, loteId, campaniaId);
        BigDecimal prod = hectareas(c.haProductivas() != null ? c.haProductivas()
                : previo.map(x -> (BigDecimal) x.get("p")).orElse(total));
        if (prod.signum() < 0) {
            throw NegocioException.invalido("Las ha productivas no pueden ser negativas.");
        }
        if (prod.compareTo(total) > 0) {
            throw NegocioException.invalido("Las ha productivas (" + prod.stripTrailingZeros().toPlainString() + ") no pueden superar las ha totales del lote ("
                    + total.stripTrailingZeros().toPlainString() + ").");
        }
        int plantas = c.plantasTotales() == null ? 0 : c.plantasTotales();
        int anio = c.anioProductivo() == null ? 0 : c.anioProductivo();
        if (plantas < 0 || anio < 0 || anio > 100) {
            throw NegocioException.invalido("Plantas y año productivo deben ser valores positivos.");
        }
        String estado = c.estadoProductivo() == null ? "" : Textos.limpio(c.estadoProductivo());
        Optional<Map<String, Object>> ex = db.fila("""
                SELECT lca_ui_id_lote_campania AS "id" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_lote = ? AND lca_ui_id_campania = ? AND lca_bo_flg_eliminacion = FALSE
                """, loteId, campaniaId);
        UUID id;
        if (ex.isPresent()) {
            id = (UUID) ex.get().get("id");
            Map<String, Object> antes = bitacora.foto("LOTE_CAMPANIA", id);
            db.ejecutar("""
                    UPDATE sch_campania.tm_lca_lote_campania
                    SET lca_ui_id_variedad = ?, lca_ui_id_portainjerto = ?, lca_de_area_productiva_ha = ?,
                        lca_i_plantas_totales = ?, lca_si_anio_productivo = ?, lca_v_estado_productivo = ?,
                        lca_v_usuario_modificacion = ?, lca_dt_fecha_modificacion = CURRENT_TIMESTAMP, lca_v_ip = ?
                    WHERE lca_ui_id_lote_campania = ?
                    """, c.variedadId(), por, prod, plantas, (short) anio, estado, a.usuario(), a.ip(), id);
            bitacora.modificado("LOTE_CAMPANIA", id, antes, a);
        } else {
            id = UuidV7.nuevo();
            db.ejecutar("""
                    INSERT INTO sch_campania.tm_lca_lote_campania
                        (lca_ui_id_lote_campania, lca_ui_id_lote, lca_ui_id_campania, lca_ui_id_variedad, lca_ui_id_portainjerto,
                         lca_de_area_productiva_ha, lca_i_plantas_totales, lca_si_anio_productivo,
                         lca_v_estado_productivo, lca_v_usuario_creacion, lca_v_usuario_modificacion, lca_v_ip)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, loteId, campaniaId, c.variedadId(), por, prod, plantas, (short) anio, estado,
                    a.usuario(), a.usuario(), a.ip());
            bitacora.creado("LOTE_CAMPANIA", id, a);
        }
        eventos.loteCampania(id, a.usuario(), a.ip());
        return id;
    }

    public void eliminarLoteCampania(UUID lcaId, Auditor a) {
        UUID cam = (UUID) db.fila("""
                SELECT lca_ui_id_campania AS "c" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_lote_campania = ? AND lca_bo_flg_eliminacion = FALSE
                """, lcaId).orElseThrow(() -> NegocioException.noEncontrado("El lote de la campaña")).get("c");
        validarCampaniaAbierta(cam);
        Map<String, Object> antes = bitacora.foto("LOTE_CAMPANIA", lcaId);
        eliminarLogico("sch_campania.tm_lca_lote_campania", "lca", "lca_ui_id_lote_campania", lcaId, a);
        bitacora.eliminado("LOTE_CAMPANIA", lcaId, antes, a);
        eventos.loteCampania(lcaId, a.usuario(), a.ip());
    }
}
