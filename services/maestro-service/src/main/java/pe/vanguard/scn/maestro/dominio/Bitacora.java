package pe.vanguard.scn.maestro.dominio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.vanguard.scn.maestro.comun.Db;
import pe.vanguard.scn.maestro.comun.UuidV7;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.Auditor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Bitácora de cambios del maestro (sch_auditoria.ta_bit_bitacora).
 * Guarda una "foto" legible del registro antes y después (nombres, no ids), solo los campos que cambiaron,
 * quién, cuándo, desde qué IP y si vino de la pantalla/API o de una carga masiva.
 * Se escribe en la misma transacción que el cambio: si el cambio se revierte, la bitácora también.
 */
@ApplicationScoped
public class Bitacora {

    @Inject
    Db db;

    private static final Map<String, String> FOTOS = Map.ofEntries(
            Map.entry("CULTIVO", """
                    SELECT cul_v_codigo AS "codigo", cul_v_nombre AS "nombre", cul_v_unidad_comercial AS "unidadComercial",
                           cul_de_kg_unidad_comercial::text AS "kgUnidadComercial", cul_v_etiqueta_sector AS "etiquetaSector"
                    FROM sch_catalogo.tm_cul_cultivo WHERE cul_ui_id_cultivo = ?
                    """),
            Map.entry("CASA_GENETICA", """
                    SELECT cge_v_codigo AS "codigo", cge_v_nombre AS "nombre" FROM sch_catalogo.tm_cge_casa_genetica WHERE cge_ui_id_casa_genetica = ?
                    """),
            Map.entry("FUNDO", """
                    SELECT cul.cul_v_nombre AS "cultivo", fun.fun_v_codigo AS "codigo", fun.fun_v_nombre AS "nombre",
                           fun.fun_de_area_poligono_ha::text AS "areaPoligonoHa", fun.fun_v_poligono_archivo AS "poligonoArchivo"
                    FROM sch_organizacion.tm_fun_fundo fun
                    JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = fun.fun_ui_id_cultivo
                    WHERE fun.fun_ui_id_fundo = ?
                    """),
            Map.entry("SECTOR", """
                    SELECT fun.fun_v_nombre AS "fundo", sec.sec_v_codigo AS "codigo", sec.sec_v_nombre AS "nombre"
                    FROM sch_organizacion.tm_sec_sector sec
                    JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = sec.sec_ui_id_fundo
                    WHERE sec.sec_ui_id_sector = ?
                    """),
            Map.entry("LOTE", """
                    SELECT fun.fun_v_nombre AS "fundo", sec.sec_v_codigo AS "sector", lot.lot_v_codigo AS "codigo",
                           lot.lot_v_centro_costo AS "centroCosto", lot.lot_de_area_ha::text AS "areaHa", sis.sis_v_nombre AS "sistema",
                           lot.lot_d_fecha_plantacion::text AS "fechaPlantacion", lot.lot_bo_flg_activo::text AS "activo",
                           lot.lot_de_area_poligono_ha::text AS "areaPoligonoHa", lot.lot_v_poligono_archivo AS "poligonoArchivo",
                           lot.lot_js_codigos_anteriores::text AS "codigosAnteriores"
                    FROM sch_organizacion.tm_lot_lote lot
                    JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
                    JOIN sch_organizacion.tm_sec_sector sec ON sec.sec_ui_id_sector = lot.lot_ui_id_sector
                    JOIN sch_catalogo.tm_sis_sistema sis ON sis.sis_ui_id_sistema = lot.lot_ui_id_sistema
                    WHERE lot.lot_ui_id_lote = ?
                    """),
            Map.entry("LOTE_CAMPANIA", """
                    SELECT cam.cam_v_codigo AS "campania", fun.fun_v_nombre AS "fundo", lot.lot_v_codigo AS "lote",
                           var.var_v_nombre AS "variedad", por.por_v_nombre AS "portainjerto",
                           lca.lca_de_area_productiva_ha::text AS "areaProductivaHa", lca.lca_i_plantas_totales::text AS "plantasTotales",
                           lca.lca_si_anio_productivo::text AS "anioProductivo", lca.lca_v_estado_productivo AS "estadoProductivo"
                    FROM sch_campania.tm_lca_lote_campania lca
                    JOIN sch_campania.tm_cam_campania cam ON cam.cam_ui_id_campania = lca.lca_ui_id_campania
                    JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
                    JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
                    JOIN sch_catalogo.tm_var_variedad var ON var.var_ui_id_variedad = lca.lca_ui_id_variedad
                    JOIN sch_catalogo.tm_por_portainjerto por ON por.por_ui_id_portainjerto = lca.lca_ui_id_portainjerto
                    WHERE lca.lca_ui_id_lote_campania = ?
                    """),
            Map.entry("VARIEDAD", """
                    SELECT cul.cul_v_codigo AS "cultivo", var.var_v_codigo AS "codigo", var.var_v_nombre AS "nombre",
                           var.var_v_color AS "color", cge.cge_v_nombre AS "casaGenetica"
                    FROM sch_catalogo.tm_var_variedad var
                    JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = var.var_ui_id_cultivo
                    JOIN sch_catalogo.tm_cge_casa_genetica cge ON cge.cge_ui_id_casa_genetica = var.var_ui_id_casa_genetica
                    WHERE var.var_ui_id_variedad = ?
                    """),
            Map.entry("ALIAS", """
                    SELECT var.var_v_nombre AS "variedad", ali.ali_v_valor_origen AS "alias"
                    FROM sch_catalogo.tm_ali_alias ali
                    JOIN sch_catalogo.tm_var_variedad var ON var.var_ui_id_variedad = ali.ali_ui_id_entidad
                    WHERE ali.ali_ui_id_alias = ?
                    """),
            Map.entry("PORTAINJERTO", """
                    SELECT cul.cul_v_codigo AS "cultivo", por.por_v_codigo AS "codigo", por.por_v_nombre AS "nombre"
                    FROM sch_catalogo.tm_por_portainjerto por
                    JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = por.por_ui_id_cultivo
                    WHERE por.por_ui_id_portainjerto = ?
                    """),
            Map.entry("SISTEMA", """
                    SELECT cul.cul_v_codigo AS "cultivo", sis.sis_v_codigo AS "codigo", sis.sis_v_nombre AS "nombre"
                    FROM sch_catalogo.tm_sis_sistema sis
                    JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = sis.sis_ui_id_cultivo
                    WHERE sis.sis_ui_id_sistema = ?
                    """),
            Map.entry("CAMPANIA", """
                    SELECT cul.cul_v_nombre AS "cultivo", cam.cam_v_codigo AS "codigo", cam.cam_v_nombre AS "nombre",
                           cam.cam_d_fecha_inicio::text AS "fechaInicio", cam.cam_d_fecha_fin::text AS "fechaFin", cam.cam_v_estado AS "estado"
                    FROM sch_campania.tm_cam_campania cam
                    JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = cam.cam_ui_id_cultivo
                    WHERE cam.cam_ui_id_campania = ?
                    """));

    /** Estado legible actual del registro (o mapa vacío si no existe). */
    public Map<String, Object> foto(String entidad, UUID id) {
        String sql = FOTOS.get(entidad);
        if (sql == null) {
            throw new IllegalArgumentException("Entidad sin foto de bitácora: " + entidad);
        }
        return db.fila(sql, id).map(m -> {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, v) -> out.put(k, v == null ? "" : v.toString()));
            return out;
        }).orElseGet(LinkedHashMap::new);
    }

    public void creado(String entidad, UUID id, Auditor a) {
        registrar(entidad, id, "CREAR", Map.of(), foto(entidad, id), a);
    }

    public void modificado(String entidad, UUID id, Map<String, Object> antes, Auditor a) {
        registrar(entidad, id, "MODIFICAR", antes, foto(entidad, id), a);
    }

    public void eliminado(String entidad, UUID id, Map<String, Object> antes, Auditor a) {
        registrar(entidad, id, "ELIMINAR", antes, Map.of(), a);
    }

    private void registrar(String entidad, UUID id, String operacion, Map<String, Object> antes, Map<String, Object> despues, Auditor a) {
        List<String> campos = new ArrayList<>();
        Map<String, Object> todos = new LinkedHashMap<>(antes);
        todos.putAll(despues);
        for (String k : todos.keySet()) {
            if (!Objects.equals(antes.get(k), despues.get(k))) {
                campos.add(k);
            }
        }
        if ("MODIFICAR".equals(operacion) && campos.isEmpty()) {
            return; // nada cambió (ej. re-subir la misma carga masiva)
        }
        // En modificaciones se guardan solo los campos que cambiaron, más los que identifican al registro.
        Map<String, Object> a0 = antes, d0 = despues;
        if ("MODIFICAR".equals(operacion)) {
            a0 = soloCampos(antes, campos);
            d0 = soloCampos(despues, campos);
        }
        String desc = describir(entidad, despues.isEmpty() ? antes : despues);
        db.ejecutar("""
                INSERT INTO sch_auditoria.ta_bit_bitacora
                    (bit_ui_id_bitacora, bit_v_entidad, bit_ui_id_registro, bit_v_operacion, bit_v_origen, bit_v_descripcion,
                     bit_js_antes, bit_js_despues, bit_js_campos, bit_v_usuario_creacion, bit_v_usuario_modificacion, bit_v_ip)
                VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?)
                """, UuidV7.nuevo(), entidad, id, operacion, a.origen(), desc.length() > 250 ? desc.substring(0, 250) : desc,
                db.json(a0), db.json(d0), db.json(campos), a.usuario(), a.usuario(), a.ip());
    }

    private static Map<String, Object> soloCampos(Map<String, Object> m, List<String> campos) {
        Map<String, Object> out = new LinkedHashMap<>();
        campos.forEach(c -> out.put(c, m.getOrDefault(c, "")));
        return out;
    }

    static String describir(String entidad, Map<String, Object> f) {
        String n = String.valueOf(f.getOrDefault("nombre", ""));
        return switch (entidad) {
            case "CASA_GENETICA" -> "Casa genética " + n;
            case "CULTIVO" -> "Cultivo " + n;
            case "FUNDO" -> "Fundo " + n;
            case "SECTOR" -> "Sector " + f.get("codigo") + " · " + f.get("fundo");
            case "LOTE" -> "Lote " + f.get("codigo") + " · " + f.get("fundo");
            case "LOTE_CAMPANIA" -> "Lote " + f.get("lote") + " · " + f.get("fundo") + " · campaña " + f.get("campania");
            case "VARIEDAD" -> "Variedad " + n + " (" + f.get("cultivo") + ")";
            case "ALIAS" -> "Alias «" + f.get("alias") + "» de " + f.get("variedad");
            case "PORTAINJERTO" -> "Portainjerto " + n + " (" + f.get("cultivo") + ")";
            case "SISTEMA" -> "Sistema " + n + " (" + f.get("cultivo") + ")";
            case "CAMPANIA" -> "Campaña " + f.get("codigo") + " · " + f.get("cultivo");
            default -> entidad;
        };
    }
}
