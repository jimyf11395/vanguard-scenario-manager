package pe.vanguard.scn.manoobra.dominio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.manoobra.comun.Db;
import pe.vanguard.scn.manoobra.comun.NegocioException;
import pe.vanguard.scn.manoobra.comun.Textos;
import pe.vanguard.scn.manoobra.comun.UuidV7;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Catálogos propios de mano de obra (áreas y labores), con bitácora de cambios en sch_auditoria.ta_bit_bitacora.
 * Fundos, lotes y campañas NO se administran aquí: llegan del maestro agrícola por Kafka.
 */
@ApplicationScoped
public class CatalogoServicio {

    public record Auditor(String usuario, String ip) {
    }

    @Inject
    Db db;

    private static final Map<String, String> FOTOS = Map.of(
            "AREA_LABOR", """
                    SELECT are_v_codigo AS "codigo", are_v_nombre AS "nombre", are_bo_flg_usa_lote::text AS "usaLote"
                    FROM sch_catalogo.tm_are_area_labor WHERE are_ui_id_area_labor = ?
                    """,
            "LABOR", """
                    SELECT a.are_v_nombre AS "area", l.lab_v_codigo AS "codigo", l.lab_v_nombre AS "nombre",
                           l.lab_v_unidad_rendimiento AS "unidadRendimiento", l.lab_v_descripcion AS "descripcion"
                    FROM sch_catalogo.tm_lab_labor l JOIN sch_catalogo.tm_are_area_labor a ON a.are_ui_id_area_labor = l.lab_ui_id_area_labor
                    WHERE l.lab_ui_id_labor = ?
                    """);

    private Map<String, Object> foto(String entidad, UUID id) {
        return db.fila(FOTOS.get(entidad), id).map(m -> {
            Map<String, Object> o = new LinkedHashMap<>();
            m.forEach((k, v) -> o.put(k, v == null ? "" : v.toString()));
            return o;
        }).orElseGet(LinkedHashMap::new);
    }

    private void bitacora(String entidad, UUID id, String op, Map<String, Object> antes, Map<String, Object> despues, Auditor a) {
        Map<String, Object> f = despues.isEmpty() ? antes : despues;
        String desc = ("LABOR".equals(entidad) ? "Labor " + f.get("nombre") + " (" + f.get("area") + ")" : "Área " + f.get("nombre"));
        registrar(entidad, id, op, "API", desc, antes, despues, a);
    }

    /** Escribe en la bitácora, en la misma transacción del cambio. En MODIFICAR guarda solo los campos que cambiaron. */
    public void registrar(String entidad, UUID id, String op, String origen, String desc, Map<String, Object> antes, Map<String, Object> despues, Auditor a) {
        List<String> campos = new ArrayList<>();
        Map<String, Object> todos = new LinkedHashMap<>(antes);
        todos.putAll(despues);
        todos.keySet().forEach(k -> {
            if (!Objects.equals(antes.get(k), despues.get(k))) {
                campos.add(k);
            }
        });
        if ("MODIFICAR".equals(op) && campos.isEmpty()) {
            return;
        }
        Map<String, Object> a0 = antes, d0 = despues;
        if ("MODIFICAR".equals(op)) {
            a0 = new LinkedHashMap<>();
            d0 = new LinkedHashMap<>();
            for (String c : campos) {
                a0.put(c, antes.getOrDefault(c, ""));
                d0.put(c, despues.getOrDefault(c, ""));
            }
        }
        db.ejecutar("""
                INSERT INTO sch_auditoria.ta_bit_bitacora
                    (bit_ui_id_bitacora, bit_v_entidad, bit_ui_id_registro, bit_v_operacion, bit_v_origen, bit_v_descripcion,
                     bit_js_antes, bit_js_despues, bit_js_campos, bit_v_usuario_creacion, bit_v_usuario_modificacion, bit_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?)
                """, UuidV7.nuevo(), entidad, id, op, origen, desc, db.json(a0), db.json(d0), db.json(campos), a.usuario(), a.usuario(), a.ip());
    }

    private long contar(String sql, Object... p) {
        return ((Number) db.fila(sql, p).orElseThrow().get("n")).longValue();
    }

    private static String codigo(String c) {
        String cod = Textos.codigo(c);
        if (cod.isEmpty() || cod.length() > 10) {
            throw NegocioException.invalido("El código debe tener entre 1 y 10 caracteres (letras o números).");
        }
        return cod;
    }

    private static String requerido(String v, String m) {
        String s = Textos.limpio(v);
        if (s.isEmpty()) {
            throw NegocioException.invalido(m);
        }
        return s;
    }

    // ------------------------------------------------------------------ áreas

    public UUID guardarArea(UUID id, String cod, String nombre, Boolean usaLote, Auditor a) {
        String c = codigo(cod);
        String n = requerido(nombre, "Indica el nombre del área.");
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_are_area_labor
                WHERE are_v_codigo = ? AND (CAST(? AS uuid) IS NULL OR are_ui_id_area_labor <> ?) AND are_bo_flg_eliminacion = FALSE
                """, c, id, id) > 0) {
            throw NegocioException.invalido("Ya existe un área con el código " + c + ".");
        }
        boolean u = usaLote == null || usaLote;
        if (id == null) {
            UUID nuevo = UuidV7.nuevo();
            db.ejecutar("""
                    INSERT INTO sch_catalogo.tm_are_area_labor (are_ui_id_area_labor, are_v_codigo, are_v_nombre, are_bo_flg_usa_lote,
                        are_v_usuario_creacion, are_v_usuario_modificacion, are_v_ip) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, nuevo, c, n, u, a.usuario(), a.usuario(), a.ip());
            bitacora("AREA_LABOR", nuevo, "CREAR", Map.of(), foto("AREA_LABOR", nuevo), a);
            return nuevo;
        }
        Map<String, Object> antes = foto("AREA_LABOR", id);
        if (antes.isEmpty()) {
            throw NegocioException.noEncontrado("El área");
        }
        db.ejecutar("""
                UPDATE sch_catalogo.tm_are_area_labor SET are_v_codigo = ?, are_v_nombre = ?, are_bo_flg_usa_lote = ?, are_v_usuario_modificacion = ?,
                       are_dt_fecha_modificacion = CURRENT_TIMESTAMP, are_v_ip = ?
                WHERE are_ui_id_area_labor = ?
                """, c, n, u, a.usuario(), a.ip(), id);
        bitacora("AREA_LABOR", id, "MODIFICAR", antes, foto("AREA_LABOR", id), a);
        return id;
    }

    public void eliminarArea(UUID id, Auditor a) {
        long labores = contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_lab_labor WHERE lab_ui_id_area_labor = ? AND lab_bo_flg_eliminacion = FALSE", id);
        if (labores > 0) {
            throw NegocioException.invalido("No se puede eliminar: el área tiene " + labores + " labores.");
        }
        Map<String, Object> antes = foto("AREA_LABOR", id);
        eliminar("sch_catalogo.tm_are_area_labor", "are", "are_ui_id_area_labor", id, a);
        bitacora("AREA_LABOR", id, "ELIMINAR", antes, Map.of(), a);
    }

    // ------------------------------------------------------------------ labores

    public UUID guardarLabor(UUID id, UUID areaId, String cod, String nombre, String unidad, String descripcion, Auditor a) {
        if (areaId == null || contar("SELECT COUNT(1) AS \"n\" FROM sch_catalogo.tm_are_area_labor WHERE are_ui_id_area_labor = ? AND are_bo_flg_eliminacion = FALSE", areaId) == 0) {
            throw NegocioException.invalido("Elige el área de la labor.");
        }
        String c = codigo(cod);
        String n = requerido(nombre, "Indica el nombre de la labor.");
        String u = Textos.limpio(unidad);
        String d = Textos.limpio(descripcion);
        if (u.length() > 30 || d.length() > 250) {
            throw NegocioException.invalido("La unidad admite 30 caracteres y la descripción 250.");
        }
        if (contar("""
                SELECT COUNT(1) AS "n" FROM sch_catalogo.tm_lab_labor
                WHERE lab_v_codigo = ? AND (CAST(? AS uuid) IS NULL OR lab_ui_id_labor <> ?) AND lab_bo_flg_eliminacion = FALSE
                """, c, id, id) > 0) {
            throw NegocioException.invalido("Ya existe una labor con el código " + c + ".");
        }
        if (id == null) {
            UUID nuevo = UuidV7.nuevo();
            db.ejecutar("""
                    INSERT INTO sch_catalogo.tm_lab_labor (lab_ui_id_labor, lab_ui_id_area_labor, lab_v_codigo, lab_v_nombre, lab_v_unidad_rendimiento,
                        lab_v_descripcion, lab_v_usuario_creacion, lab_v_usuario_modificacion, lab_v_ip) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, nuevo, areaId, c, n, u, d, a.usuario(), a.usuario(), a.ip());
            bitacora("LABOR", nuevo, "CREAR", Map.of(), foto("LABOR", nuevo), a);
            return nuevo;
        }
        Map<String, Object> antes = foto("LABOR", id);
        if (antes.isEmpty()) {
            throw NegocioException.noEncontrado("La labor");
        }
        db.ejecutar("""
                UPDATE sch_catalogo.tm_lab_labor SET lab_ui_id_area_labor = ?, lab_v_codigo = ?, lab_v_nombre = ?, lab_v_unidad_rendimiento = ?,
                       lab_v_descripcion = ?, lab_v_usuario_modificacion = ?, lab_dt_fecha_modificacion = CURRENT_TIMESTAMP, lab_v_ip = ?
                WHERE lab_ui_id_labor = ?
                """, areaId, c, n, u, d, a.usuario(), a.ip(), id);
        bitacora("LABOR", id, "MODIFICAR", antes, foto("LABOR", id), a);
        return id;
    }

    public void eliminarLabor(UUID id, Auditor a) {
        Map<String, Object> antes = foto("LABOR", id);
        eliminar("sch_catalogo.tm_lab_labor", "lab", "lab_ui_id_labor", id, a);
        bitacora("LABOR", id, "ELIMINAR", antes, Map.of(), a);
    }

    private void eliminar(String tabla, String p, String idCol, UUID id, Auditor a) {
        int n = db.ejecutar("UPDATE " + tabla + " SET " + p + "_bo_flg_eliminacion = TRUE, " + p + "_v_usuario_eliminacion = ?, " + p
                + "_dt_fecha_eliminacion = CURRENT_TIMESTAMP, " + p + "_v_usuario_modificacion = ?, " + p + "_dt_fecha_modificacion = CURRENT_TIMESTAMP, "
                + p + "_v_ip = ? WHERE " + idCol + " = ? AND " + p + "_bo_flg_eliminacion = FALSE", a.usuario(), a.usuario(), a.ip(), id);
        if (n == 0) {
            throw NegocioException.noEncontrado("El registro");
        }
    }
}
