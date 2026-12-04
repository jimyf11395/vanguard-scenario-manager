package pe.vanguard.scn.proyecciones.integracion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;
import pe.vanguard.scn.proyecciones.comun.Db;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mantiene sch_replica con los eventos del maestro agrícola. Proyecciones nunca consulta la base
 * del maestro (lineamiento: cada sistema es dueño de sus datos; integración solo por APIs o eventos).
 */
@ApplicationScoped
public class ReplicaMaestro {
    private static final Logger LOG = Logger.getLogger(ReplicaMaestro.class);
    private static final String USR = "sistema.replica";

    @Inject
    Db db;
    @Inject
    ObjectMapper mapper;

    @Incoming("replica-campania")
    @Blocking
    @Transactional
    public void campania(String json) throws Exception {
        JsonNode p = mapper.readTree(json);
        UUID id = UUID.fromString(p.get("id").asText());
        int n = db.ejecutar("""
                UPDATE sch_replica.tm_rcp_campania SET rcp_v_codigo = ?, rcp_v_nombre = ?, rcp_v_cultivo_codigo = ?,
                       rcp_v_cultivo_nombre = ?, rcp_v_unidad_negocio = ?, rcp_d_fecha_inicio = ?, rcp_d_fecha_fin = ?,
                       rcp_v_estado = ?, rcp_v_unidad_comercial = ?, rcp_de_kg_unidad_comercial = ?, rcp_v_etiqueta_sector = ?,
                       rcp_bo_flg_eliminacion = ?, rcp_v_usuario_modificacion = ?, rcp_dt_fecha_modificacion = CURRENT_TIMESTAMP
                WHERE rcp_ui_id_campania = ?
                """, txt(p, "codigo"), txt(p, "nombre"), txt(p, "cultivoCodigo"), txt(p, "cultivoNombre"), txt(p, "unidadNegocio"),
                LocalDate.parse(txt(p, "fechaInicio")), LocalDate.parse(txt(p, "fechaFin")), txt(p, "estado"),
                txt(p, "unidadComercial"), new BigDecimal(txt(p, "kgUnidadComercial")), txt(p, "etiquetaSector"),
                p.path("eliminado").asBoolean(false), USR, id);
        if (n == 0) {
            db.ejecutar("""
                    INSERT INTO sch_replica.tm_rcp_campania
                        (rcp_ui_id_campania, rcp_v_codigo, rcp_v_nombre, rcp_v_cultivo_codigo, rcp_v_cultivo_nombre, rcp_v_unidad_negocio,
                         rcp_d_fecha_inicio, rcp_d_fecha_fin, rcp_v_estado, rcp_v_unidad_comercial, rcp_de_kg_unidad_comercial,
                         rcp_v_etiqueta_sector, rcp_bo_flg_eliminacion, rcp_v_usuario_creacion, rcp_v_usuario_modificacion)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, txt(p, "codigo"), txt(p, "nombre"), txt(p, "cultivoCodigo"), txt(p, "cultivoNombre"), txt(p, "unidadNegocio"),
                    LocalDate.parse(txt(p, "fechaInicio")), LocalDate.parse(txt(p, "fechaFin")), txt(p, "estado"),
                    txt(p, "unidadComercial"), new BigDecimal(txt(p, "kgUnidadComercial")), txt(p, "etiquetaSector"),
                    p.path("eliminado").asBoolean(false), USR, USR);
        }
        LOG.debugf("Réplica campaña %s actualizada", id);
    }

    @Incoming("replica-variedad")
    @Blocking
    @Transactional
    public void variedad(String json) throws Exception {
        JsonNode p = mapper.readTree(json);
        UUID id = UUID.fromString(p.get("id").asText());
        List<String> alias = new ArrayList<>();
        p.path("alias").forEach(a -> alias.add(a.asText()));
        int n = db.ejecutar("""
                UPDATE sch_replica.tm_rva_variedad SET rva_v_cultivo_codigo = ?, rva_v_codigo = ?, rva_v_nombre = ?,
                       rva_js_alias = CAST(? AS jsonb), rva_bo_flg_eliminacion = ?, rva_v_usuario_modificacion = ?,
                       rva_dt_fecha_modificacion = CURRENT_TIMESTAMP
                WHERE rva_ui_id_variedad = ?
                """, txt(p, "cultivoCodigo"), txt(p, "codigo"), txt(p, "nombre"), db.json(alias), p.path("eliminado").asBoolean(false), USR, id);
        if (n == 0) {
            db.ejecutar("""
                    INSERT INTO sch_replica.tm_rva_variedad
                        (rva_ui_id_variedad, rva_v_cultivo_codigo, rva_v_codigo, rva_v_nombre, rva_js_alias, rva_bo_flg_eliminacion,
                         rva_v_usuario_creacion, rva_v_usuario_modificacion)
                    VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?)
                    """, id, txt(p, "cultivoCodigo"), txt(p, "codigo"), txt(p, "nombre"), db.json(alias), p.path("eliminado").asBoolean(false), USR, USR);
        }
    }

    @Incoming("replica-lote")
    @Blocking
    @Transactional
    public void loteCampania(String json) throws Exception {
        JsonNode p = mapper.readTree(json);
        UUID id = UUID.fromString(p.get("id").asText());
        Object[] v = {UUID.fromString(txt(p, "campaniaId")), UUID.fromString(txt(p, "loteId")), txt(p, "fundoCodigo"), txt(p, "fundoNombre"),
                txt(p, "sectorCodigo"), txt(p, "sectorNombre"), txt(p, "loteCodigo"), new BigDecimal(txt(p, "areaHa")),
                UUID.fromString(txt(p, "variedadId")), txt(p, "variedadNombre"), (short) p.path("anioProductivo").asInt(0),
                p.path("eliminado").asBoolean(false), db.json(anteriores(p))};
        int n = db.ejecutar("""
                UPDATE sch_replica.tm_rlc_lote_campania SET rlc_ui_id_campania = ?, rlc_ui_id_lote = ?, rlc_v_fundo_codigo = ?,
                       rlc_v_fundo_nombre = ?, rlc_v_sector_codigo = ?, rlc_v_sector_nombre = ?, rlc_v_lote_codigo = ?,
                       rlc_de_area_ha = ?, rlc_ui_id_variedad = ?, rlc_v_variedad_nombre = ?, rlc_si_anio_productivo = ?,
                       rlc_bo_flg_eliminacion = ?, rlc_js_codigos_anteriores = CAST(? AS jsonb), rlc_v_usuario_modificacion = ?,
                       rlc_dt_fecha_modificacion = CURRENT_TIMESTAMP
                WHERE rlc_ui_id_lote_campania = ?
                """, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], USR, id);
        if (n == 0) {
            db.ejecutar("""
                    INSERT INTO sch_replica.tm_rlc_lote_campania
                        (rlc_ui_id_lote_campania, rlc_ui_id_campania, rlc_ui_id_lote, rlc_v_fundo_codigo, rlc_v_fundo_nombre,
                         rlc_v_sector_codigo, rlc_v_sector_nombre, rlc_v_lote_codigo, rlc_de_area_ha, rlc_ui_id_variedad,
                         rlc_v_variedad_nombre, rlc_si_anio_productivo, rlc_bo_flg_eliminacion, rlc_js_codigos_anteriores,
                         rlc_v_usuario_creacion, rlc_v_usuario_modificacion)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                    """, id, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], USR, USR);
        }
    }

    private static List<String> anteriores(JsonNode p) {
        List<String> l = new ArrayList<>();
        p.path("codigosAnteriores").forEach(x -> l.add(x.asText()));
        return l;
    }

    private static String txt(JsonNode p, String campo) {
        JsonNode n = p.get(campo);
        return n == null || n.isNull() ? "" : n.asText();
    }
}
