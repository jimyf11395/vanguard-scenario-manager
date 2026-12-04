package pe.vanguard.scn.maestro.integracion;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.maestro.comun.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Arma los eventos de dominio del maestro (contratos v1) y los deja en el outbox.
 * Los eventos son "estado completo" con clave = id, sobre tópicos compactados,
 * para que un consumidor nuevo pueda reconstruir su réplica leyendo desde el inicio.
 */
@ApplicationScoped
public class Eventos {
    public static final String T_CAMPANIA = "maestro.campania.cambiado.v1";
    public static final String T_LOTE_CAMPANIA = "maestro.lote-campania.cambiado.v1";
    public static final String T_VARIEDAD = "maestro.variedad.cambiado.v1";

    @Inject
    Db db;

    @Inject
    Outbox outbox;

    public void campania(UUID id, String usuario, String ip) {
        db.fila("""
                SELECT cam.cam_ui_id_campania::text AS "id", cam.cam_v_codigo AS "codigo", cam.cam_v_nombre AS "nombre",
                       cul.cul_v_codigo AS "cultivoCodigo", cul.cul_v_nombre AS "cultivoNombre",
                       cul.cul_v_nombre AS "unidadNegocio", cam.cam_d_fecha_inicio::text AS "fechaInicio",
                       cam.cam_d_fecha_fin::text AS "fechaFin", cam.cam_v_estado AS "estado",
                       cul.cul_v_unidad_comercial AS "unidadComercial", cul.cul_de_kg_unidad_comercial AS "kgUnidadComercial",
                       cul.cul_v_etiqueta_sector AS "etiquetaSector", cam.cam_bo_flg_eliminacion AS "eliminado"
                FROM sch_campania.tm_cam_campania cam
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = cam.cam_ui_id_cultivo
                WHERE cam.cam_ui_id_campania = ?
                """, id).ifPresent(p -> outbox.encolar(T_CAMPANIA, id.toString(), p, usuario, ip));
    }

    public void variedad(UUID id, String usuario, String ip) {
        db.fila("""
                SELECT var.var_ui_id_variedad::text AS "id", cul.cul_v_codigo AS "cultivoCodigo",
                       var.var_v_codigo AS "codigo", var.var_v_nombre AS "nombre", var.var_bo_flg_eliminacion AS "eliminado"
                FROM sch_catalogo.tm_var_variedad var
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = var.var_ui_id_cultivo
                WHERE var.var_ui_id_variedad = ?
                """, id).ifPresent(p -> {
            List<String> alias = new ArrayList<>();
            db.filas("""
                    SELECT ali_v_valor_normalizado AS "valor" FROM sch_catalogo.tm_ali_alias
                    WHERE ali_v_entidad = 'VARIEDAD' AND ali_ui_id_entidad = ? AND ali_bo_flg_eliminacion = FALSE
                    """, id).forEach(a -> alias.add((String) a.get("valor")));
            p.put("alias", alias);
            outbox.encolar(T_VARIEDAD, id.toString(), p, usuario, ip);
        });
    }

    private static final String SQL_LCA = """
            SELECT lca.lca_ui_id_lote_campania::text AS "id", lca.lca_ui_id_campania::text AS "campaniaId",
                   lot.lot_ui_id_lote::text AS "loteId", fun.fun_v_codigo AS "fundoCodigo", fun.fun_v_nombre AS "fundoNombre",
                   sec.sec_v_codigo AS "sectorCodigo", sec.sec_v_nombre AS "sectorNombre", lot.lot_v_codigo AS "loteCodigo",
                   lca.lca_de_area_productiva_ha AS "areaHa", var.var_ui_id_variedad::text AS "variedadId",
                   var.var_v_nombre AS "variedadNombre", lca.lca_si_anio_productivo AS "anioProductivo",
                   lot.lot_js_codigos_anteriores AS "codigosAnteriores",
                   (lca.lca_bo_flg_eliminacion OR lot.lot_bo_flg_eliminacion OR NOT lot.lot_bo_flg_activo) AS "eliminado"
            FROM sch_campania.tm_lca_lote_campania lca
            JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
            JOIN sch_organizacion.tm_sec_sector sec ON sec.sec_ui_id_sector = lot.lot_ui_id_sector
            JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
            JOIN sch_catalogo.tm_var_variedad var ON var.var_ui_id_variedad = lca.lca_ui_id_variedad
            """;

    public void loteCampania(UUID id, String usuario, String ip) {
        db.filas(SQL_LCA + " WHERE lca.lca_ui_id_lote_campania = ?", id)
                .forEach(p -> outbox.encolar(T_LOTE_CAMPANIA, (String) p.get("id"), p, usuario, ip));
    }

    /** Republica todos los lotes-campaña que cumplan un filtro (ej. tras renombrar un fundo o una variedad). */
    public void lotesCampaniaDonde(String filtroSql, Object param, String usuario, String ip) {
        List<Map<String, Object>> l = param == null ? db.filas(SQL_LCA) : db.filas(SQL_LCA + " WHERE " + filtroSql, param);
        l.forEach(p -> outbox.encolar(T_LOTE_CAMPANIA, (String) p.get("id"), p, usuario, ip));
    }

    /** Republica todo el maestro (útil al levantar un consumidor nuevo). */
    public int republicarTodo(String usuario, String ip) {
        int n = 0;
        for (Map<String, Object> c : db.filas("SELECT cam_ui_id_campania AS id FROM sch_campania.tm_cam_campania")) {
            campania((UUID) c.get("id"), usuario, ip);
            n++;
        }
        for (Map<String, Object> v : db.filas("SELECT var_ui_id_variedad AS id FROM sch_catalogo.tm_var_variedad")) {
            variedad((UUID) v.get("id"), usuario, ip);
            n++;
        }
        List<Map<String, Object>> l = db.filas(SQL_LCA);
        l.forEach(p -> outbox.encolar(T_LOTE_CAMPANIA, (String) p.get("id"), p, usuario, ip));
        return n + l.size();
    }
}
