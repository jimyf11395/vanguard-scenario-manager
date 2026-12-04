package pe.vanguard.scn.maestro.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import pe.vanguard.scn.maestro.comun.Contexto;
import pe.vanguard.scn.maestro.comun.Db;
import pe.vanguard.scn.maestro.comun.NegocioException;
import pe.vanguard.scn.maestro.comun.Roles;
import pe.vanguard.scn.maestro.dominio.MaestroServicio;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.Auditor;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.ConfigLote;
import pe.vanguard.scn.maestro.dominio.Poligonos;
import pe.vanguard.scn.maestro.integracion.Eventos;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * API del maestro agrícola (modelo v2). Lectura para todos los roles; escritura solo para scn-admin-maestro.
 * El cultivo es la unidad de negocio. Las listas devuelven los ids de los maestros relacionados para los dropdowns.
 */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Maestro agrícola")
@RolesAllowed({Roles.CONSULTA, Roles.PLANIFICADOR, Roles.ADMIN_MAESTRO, Roles.ADMIN_REGLAS, Roles.APROBADOR})
public class MaestroResource {

    @Inject
    Db db;
    @Inject
    MaestroServicio svc;
    @Inject
    Contexto ctx;
    @Inject
    Eventos eventos;
    @Inject
    Poligonos poligonos;

    private Auditor a() {
        return new Auditor(ctx.usuario(), ctx.ip(), "API");
    }

    private static String cultivoOpcional(String c) {
        return c == null || c.isBlank() ? null : c.trim().toUpperCase();
    }

    /** Hectáreas productivas de la campaña más reciente de cada cultivo (referencia para fundos y sectores). */
    private static final String CAMPANIA_REFERENCIA = """
            (SELECT c.cam_ui_id_campania FROM sch_campania.tm_cam_campania c
              WHERE c.cam_ui_id_cultivo = %s AND c.cam_bo_flg_eliminacion = FALSE
              ORDER BY c.cam_d_fecha_inicio DESC LIMIT 1)""";

    // ------------------------------------------------------------------ cultivos (= unidades de negocio)

    @GET
    @Path("cultivos")
    @Operation(summary = "Cultivos (unidades de negocio) con su unidad comercial y la etiqueta del sector")
    public List<Map<String, Object>> cultivos() {
        return db.filas("""
                SELECT cul.cul_ui_id_cultivo AS "id", cul.cul_v_codigo AS "codigo", cul.cul_v_nombre AS "nombre",
                       cul.cul_v_unidad_comercial AS "unidadComercial", cul.cul_de_kg_unidad_comercial AS "kgUnidadComercial",
                       cul.cul_v_etiqueta_sector AS "etiquetaSector",
                       (SELECT COUNT(1) FROM sch_organizacion.tm_fun_fundo f WHERE f.fun_ui_id_cultivo = cul.cul_ui_id_cultivo
                          AND f.fun_bo_flg_eliminacion = FALSE) AS "fundos",
                       (SELECT COUNT(1) FROM sch_campania.tm_cam_campania c WHERE c.cam_ui_id_cultivo = cul.cul_ui_id_cultivo
                          AND c.cam_bo_flg_eliminacion = FALSE) AS "campanias"
                FROM sch_catalogo.tm_cul_cultivo cul WHERE cul.cul_bo_flg_eliminacion = FALSE ORDER BY cul.cul_v_nombre
                """);
    }

    public record CultivoBody(String nombre, String unidadComercial, BigDecimal kgUnidadComercial, String etiquetaSector) {
    }

    @PUT
    @Path("cultivos/{codigo}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Edita nombre, unidad comercial, kg por unidad y etiqueta del sector (el código es la clave de integración)")
    public void actualizarCultivo(@PathParam("codigo") String codigo, CultivoBody b) {
        svc.actualizarCultivo(codigo, b.nombre(), b.unidadComercial(), b.kgUnidadComercial(), b.etiquetaSector(), a());
    }

    // ------------------------------------------------------------------ casas genéticas

    @GET
    @Path("casas-geneticas")
    public List<Map<String, Object>> casasGeneticas() {
        return db.filas("""
                SELECT cge.cge_ui_id_casa_genetica AS "id", cge.cge_v_codigo AS "codigo", cge.cge_v_nombre AS "nombre",
                       (SELECT COUNT(1) FROM sch_catalogo.tm_var_variedad v WHERE v.var_ui_id_casa_genetica = cge.cge_ui_id_casa_genetica
                          AND v.var_bo_flg_eliminacion = FALSE) AS "variedades"
                FROM sch_catalogo.tm_cge_casa_genetica cge WHERE cge.cge_bo_flg_eliminacion = FALSE
                ORDER BY CASE WHEN cge.cge_v_codigo = 'ND' THEN 0 ELSE 1 END, cge.cge_v_nombre
                """);
    }

    public record CasaBody(String codigo, String nombre) {
    }

    @POST
    @Path("casas-geneticas")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearCasa(CasaBody b) {
        return Map.of("id", svc.casaGenetica(b.codigo(), b.nombre(), a()));
    }

    @PUT
    @Path("casas-geneticas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarCasa(@PathParam("id") UUID id, CasaBody b) {
        svc.actualizarCasaGenetica(id, b.codigo(), b.nombre(), a());
    }

    @DELETE
    @Path("casas-geneticas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarCasa(@PathParam("id") UUID id) {
        svc.eliminarCasaGenetica(id, a());
    }

    // ------------------------------------------------------------------ variedades y alias

    @GET
    @Path("variedades")
    @Operation(summary = "Variedades (de un cultivo o de todos) con color, casa genética, alias y lotes que las usan")
    public List<Map<String, Object>> variedades(@QueryParam("cultivo") String cultivo) {
        String cul = cultivoOpcional(cultivo);
        List<Map<String, Object>> vars = db.filas("""
                SELECT var.var_ui_id_variedad AS "id", cul.cul_v_codigo AS "cultivoCodigo", cul.cul_v_nombre AS "cultivoNombre",
                       var.var_v_codigo AS "codigo", var.var_v_nombre AS "nombre", var.var_v_color AS "color",
                       cge.cge_ui_id_casa_genetica AS "casaGeneticaId", cge.cge_v_nombre AS "casaGenetica",
                       (SELECT COUNT(1) FROM sch_campania.tm_lca_lote_campania lca
                         WHERE lca.lca_ui_id_variedad = var.var_ui_id_variedad AND lca.lca_bo_flg_eliminacion = FALSE) AS "lotes"
                FROM sch_catalogo.tm_var_variedad var
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = var.var_ui_id_cultivo
                JOIN sch_catalogo.tm_cge_casa_genetica cge ON cge.cge_ui_id_casa_genetica = var.var_ui_id_casa_genetica
                WHERE var.var_bo_flg_eliminacion = FALSE AND (CAST(? AS varchar) IS NULL OR cul.cul_v_codigo = ?)
                ORDER BY cul.cul_v_codigo, var.var_v_nombre
                """, cul, cul);
        for (Map<String, Object> v : vars) {
            v.put("alias", db.filas("""
                    SELECT ali_ui_id_alias AS "id", ali_v_valor_origen AS "valor" FROM sch_catalogo.tm_ali_alias
                    WHERE ali_v_entidad = 'VARIEDAD' AND ali_ui_id_entidad = ? AND ali_bo_flg_eliminacion = FALSE
                    ORDER BY ali_v_valor_origen
                    """, v.get("id")));
        }
        return vars;
    }

    public record VariedadBody(String cultivo, String codigo, String nombre, String color, UUID casaGeneticaId) {
    }

    @POST
    @Path("variedades")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearVariedad(VariedadBody b) {
        UUID cul = (UUID) svc.cultivo(b.cultivo()).get("id");
        UUID id = svc.variedad(cul, b.nombre(), b.codigo(), a());
        if (b.color() != null || b.casaGeneticaId() != null) {
            svc.actualizarVariedad(id, null, null, null, b.color(), b.casaGeneticaId(), a());
        }
        return Map.of("id", id);
    }

    @PUT
    @Path("variedades/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Edita cultivo, código (3 caracteres), nombre, color y casa genética de la variedad")
    public void actualizarVariedad(@PathParam("id") UUID id, VariedadBody b) {
        svc.actualizarVariedad(id, b.cultivo(), b.codigo(), b.nombre(), b.color(), b.casaGeneticaId(), a());
    }

    @DELETE
    @Path("variedades/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarVariedad(@PathParam("id") UUID id) {
        svc.eliminarVariedad(id, a());
    }

    @GET
    @Path("alias")
    public List<Map<String, Object>> alias(@QueryParam("cultivo") String cultivo) {
        String cul = cultivoOpcional(cultivo);
        return db.filas("""
                SELECT ali.ali_ui_id_alias AS "id", ali.ali_v_valor_origen AS "valor", var.var_ui_id_variedad AS "variedadId",
                       var.var_v_nombre AS "variedad", cul.cul_v_codigo AS "cultivoCodigo"
                FROM sch_catalogo.tm_ali_alias ali
                JOIN sch_catalogo.tm_var_variedad var ON var.var_ui_id_variedad = ali.ali_ui_id_entidad
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = var.var_ui_id_cultivo
                WHERE ali.ali_v_entidad = 'VARIEDAD' AND ali.ali_bo_flg_eliminacion = FALSE
                  AND (CAST(? AS varchar) IS NULL OR cul.cul_v_codigo = ?)
                ORDER BY var.var_v_nombre, ali.ali_v_valor_origen
                """, cul, cul);
    }

    public record AliasBody(UUID variedadId, String valor) {
    }

    @POST
    @Path("alias")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearAlias(AliasBody b) {
        if (b.variedadId() == null) {
            throw NegocioException.invalido("Elige la variedad del alias.");
        }
        return Map.of("id", svc.alias(b.variedadId(), b.valor(), a()));
    }

    @PUT
    @Path("alias/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarAlias(@PathParam("id") UUID id, AliasBody b) {
        svc.actualizarAlias(id, b.variedadId(), b.valor(), a());
    }

    @DELETE
    @Path("alias/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarAlias(@PathParam("id") UUID id) {
        svc.eliminarAlias(id, a());
    }

    // ------------------------------------------------------------------ portainjertos y sistemas

    private List<Map<String, Object>> catalogo(String tabla, String p, String idCol, String usoSql, String cultivo) {
        String cul = cultivoOpcional(cultivo);
        return db.filas("SELECT x." + idCol + " AS \"id\", cul.cul_v_codigo AS \"cultivoCodigo\", x." + p + "_v_codigo AS \"codigo\", x."
                + p + "_v_nombre AS \"nombre\", (" + usoSql + ") AS \"lotes\" FROM " + tabla
                + " x JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = x." + p + "_ui_id_cultivo WHERE x." + p
                + "_bo_flg_eliminacion = FALSE AND (CAST(? AS varchar) IS NULL OR cul.cul_v_codigo = ?) ORDER BY cul.cul_v_codigo, x." + p + "_v_nombre",
                cul, cul);
    }

    @GET
    @Path("portainjertos")
    public List<Map<String, Object>> portainjertos(@QueryParam("cultivo") String cultivo) {
        return catalogo("sch_catalogo.tm_por_portainjerto", "por", "por_ui_id_portainjerto",
                "SELECT COUNT(1) FROM sch_campania.tm_lca_lote_campania lca WHERE lca.lca_ui_id_portainjerto = x.por_ui_id_portainjerto AND lca.lca_bo_flg_eliminacion = FALSE", cultivo);
    }

    @GET
    @Path("sistemas")
    public List<Map<String, Object>> sistemas(@QueryParam("cultivo") String cultivo) {
        return catalogo("sch_catalogo.tm_sis_sistema", "sis", "sis_ui_id_sistema",
                "SELECT COUNT(1) FROM sch_organizacion.tm_lot_lote l WHERE l.lot_ui_id_sistema = x.sis_ui_id_sistema AND l.lot_bo_flg_eliminacion = FALSE", cultivo);
    }

    public record CatalogoBody(String cultivo, String codigo, String nombre) {
    }

    @POST
    @Path("portainjertos")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearPortainjerto(CatalogoBody b) {
        return Map.of("id", svc.catalogoSimple("por", (UUID) svc.cultivo(b.cultivo()).get("id"), b.nombre(), a()));
    }

    @POST
    @Path("sistemas")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearSistema(CatalogoBody b) {
        return Map.of("id", svc.catalogoSimple("sis", (UUID) svc.cultivo(b.cultivo()).get("id"), b.nombre(), a()));
    }

    @PUT
    @Path("portainjertos/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarPortainjerto(@PathParam("id") UUID id, CatalogoBody b) {
        svc.actualizarCatalogo("por", id, b.cultivo(), b.codigo(), b.nombre(), a());
    }

    @PUT
    @Path("sistemas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarSistema(@PathParam("id") UUID id, CatalogoBody b) {
        svc.actualizarCatalogo("sis", id, b.cultivo(), b.codigo(), b.nombre(), a());
    }

    @DELETE
    @Path("portainjertos/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarPortainjerto(@PathParam("id") UUID id) {
        svc.eliminarCatalogo("por", id, a());
    }

    @DELETE
    @Path("sistemas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarSistema(@PathParam("id") UUID id) {
        svc.eliminarCatalogo("sis", id, a());
    }

    // ------------------------------------------------------------------ fundos y sectores

    @GET
    @Path("fundos")
    @Operation(summary = "Fundos con sectores, lotes, ha totales, ha productivas (campaña más reciente) y polígono")
    public List<Map<String, Object>> fundos(@QueryParam("cultivo") String cultivo) {
        String cul = cultivoOpcional(cultivo);
        List<Map<String, Object>> f = db.filas("""
                SELECT fun.fun_ui_id_fundo AS "id", fun.fun_v_codigo AS "codigo", fun.fun_v_nombre AS "nombre",
                       cul.cul_v_codigo AS "cultivoCodigo", cul.cul_v_nombre AS "cultivoNombre",
                       fun.fun_de_area_poligono_ha AS "areaPoligonoHa", fun.fun_v_poligono_archivo AS "poligonoArchivo",
                       (SELECT COUNT(1) FROM sch_organizacion.tm_lot_lote lot
                         WHERE lot.lot_ui_id_fundo = fun.fun_ui_id_fundo AND lot.lot_bo_flg_eliminacion = FALSE) AS "lotes",
                       (SELECT COALESCE(SUM(lot.lot_de_area_ha), 0) FROM sch_organizacion.tm_lot_lote lot
                         WHERE lot.lot_ui_id_fundo = fun.fun_ui_id_fundo AND lot.lot_bo_flg_eliminacion = FALSE) AS "haTotales",
                       (SELECT COALESCE(SUM(lca.lca_de_area_productiva_ha), 0) FROM sch_campania.tm_lca_lote_campania lca
                          JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
                         WHERE lot.lot_ui_id_fundo = fun.fun_ui_id_fundo AND lot.lot_bo_flg_eliminacion = FALSE AND lca.lca_bo_flg_eliminacion = FALSE
                           AND lca.lca_ui_id_campania = %s) AS "haProductivas",
                       (SELECT c.cam_v_codigo FROM sch_campania.tm_cam_campania c WHERE c.cam_ui_id_campania = %s) AS "campaniaReferencia"
                FROM sch_organizacion.tm_fun_fundo fun
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = fun.fun_ui_id_cultivo
                WHERE fun.fun_bo_flg_eliminacion = FALSE AND (CAST(? AS varchar) IS NULL OR cul.cul_v_codigo = ?)
                ORDER BY cul.cul_v_nombre, fun.fun_v_nombre
                """.formatted(CAMPANIA_REFERENCIA.formatted("fun.fun_ui_id_cultivo"), CAMPANIA_REFERENCIA.formatted("fun.fun_ui_id_cultivo")), cul, cul);
        for (Map<String, Object> x : f) {
            x.put("sectores", db.filas("""
                    SELECT sec_ui_id_sector AS "id", sec_v_codigo AS "codigo", sec_v_nombre AS "nombre"
                    FROM sch_organizacion.tm_sec_sector
                    WHERE sec_ui_id_fundo = ? AND sec_bo_flg_eliminacion = FALSE ORDER BY sec_v_codigo
                    """, x.get("id")));
        }
        return f;
    }

    public record FundoBody(String cultivo, String codigo, String nombre) {
    }

    @POST
    @Path("fundos")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearFundo(FundoBody b) {
        return Map.of("id", svc.fundo((UUID) svc.cultivo(b.cultivo()).get("id"), b.codigo(), b.nombre(), a()));
    }

    @PUT
    @Path("fundos/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Edita cultivo, código (2 caracteres) y nombre del fundo")
    public void actualizarFundo(@PathParam("id") UUID id, FundoBody b) {
        svc.actualizarFundo(id, b.cultivo(), b.codigo(), b.nombre(), a());
    }

    @DELETE
    @Path("fundos/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarFundo(@PathParam("id") UUID id) {
        svc.eliminarFundo(id, a());
    }

    @GET
    @Path("sectores")
    @Operation(summary = "Sectores con lotes, ha totales y ha productivas (campaña más reciente del cultivo)")
    public List<Map<String, Object>> sectores() {
        return db.filas("""
                SELECT sec.sec_ui_id_sector AS "id", sec.sec_v_codigo AS "codigo", sec.sec_v_nombre AS "nombre",
                       fun.fun_ui_id_fundo AS "fundoId", fun.fun_v_nombre AS "fundo", cul.cul_v_codigo AS "cultivoCodigo",
                       (SELECT COUNT(1) FROM sch_organizacion.tm_lot_lote lot
                         WHERE lot.lot_ui_id_sector = sec.sec_ui_id_sector AND lot.lot_bo_flg_eliminacion = FALSE) AS "lotes",
                       (SELECT COALESCE(SUM(lot.lot_de_area_ha), 0) FROM sch_organizacion.tm_lot_lote lot
                         WHERE lot.lot_ui_id_sector = sec.sec_ui_id_sector AND lot.lot_bo_flg_eliminacion = FALSE) AS "haTotales",
                       (SELECT COALESCE(SUM(lca.lca_de_area_productiva_ha), 0) FROM sch_campania.tm_lca_lote_campania lca
                          JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
                         WHERE lot.lot_ui_id_sector = sec.sec_ui_id_sector AND lot.lot_bo_flg_eliminacion = FALSE AND lca.lca_bo_flg_eliminacion = FALSE
                           AND lca.lca_ui_id_campania = %s) AS "haProductivas"
                FROM sch_organizacion.tm_sec_sector sec
                JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = sec.sec_ui_id_fundo
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = fun.fun_ui_id_cultivo
                WHERE sec.sec_bo_flg_eliminacion = FALSE AND fun.fun_bo_flg_eliminacion = FALSE
                ORDER BY fun.fun_v_nombre, sec.sec_v_codigo
                """.formatted(CAMPANIA_REFERENCIA.formatted("fun.fun_ui_id_cultivo")));
    }

    public record SectorBody(UUID fundoId, String codigo, String nombre) {
    }

    @POST
    @Path("sectores")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearSector(SectorBody b) {
        if (b.fundoId() == null || b.codigo() == null || b.codigo().isBlank()) {
            throw NegocioException.invalido("Indica fundo y código del sector.");
        }
        return Map.of("id", svc.sector(b.fundoId(), b.codigo(), b.nombre(), a()));
    }

    @PUT
    @Path("sectores/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarSector(@PathParam("id") UUID id, SectorBody b) {
        svc.actualizarSector(id, b.fundoId(), b.codigo(), b.nombre(), a());
    }

    @DELETE
    @Path("sectores/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarSector(@PathParam("id") UUID id) {
        svc.eliminarSector(id, a());
    }

    @PUT
    @Path("lotes/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Edita el lote físico: fundo, sector, código, ha totales, plantación, activo, sistema y centro de costo")
    public void actualizarLote(@PathParam("id") UUID id, MaestroServicio.CambioLote b) {
        svc.actualizarLote(id, b, a());
    }

    // ------------------------------------------------------------------ polígonos

    private Map<String, Object> subirPoligono(String entidad, UUID id, FileUpload archivo) throws Exception {
        if (archivo == null) {
            throw NegocioException.invalido("Adjunta el archivo en el campo 'archivo'.");
        }
        if (Files.size(archivo.uploadedFile()) > 10L * 1024 * 1024) {
            throw NegocioException.invalido("El archivo del polígono supera 10 MB.");
        }
        Poligonos.Poligono p = poligonos.leer(Files.readAllBytes(archivo.uploadedFile()), archivo.fileName());
        svc.poligono(entidad, id, p, archivo.fileName(), a());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("areaHa", p.areaHa());
        out.put("puntos", p.puntos());
        out.put("archivo", archivo.fileName());
        return out;
    }

    @POST
    @Path("lotes/{id}/poligono")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Carga el polígono del lote desde KMZ, KML o GeoJSON y calcula su área")
    public Map<String, Object> poligonoLote(@PathParam("id") UUID id, @RestForm("archivo") FileUpload archivo) throws Exception {
        return subirPoligono("LOTE", id, archivo);
    }

    @POST
    @Path("fundos/{id}/poligono")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Carga el polígono del fundo desde KMZ, KML o GeoJSON y calcula su área")
    public Map<String, Object> poligonoFundo(@PathParam("id") UUID id, @RestForm("archivo") FileUpload archivo) throws Exception {
        return subirPoligono("FUNDO", id, archivo);
    }

    @DELETE
    @Path("lotes/{id}/poligono")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void quitarPoligonoLote(@PathParam("id") UUID id) {
        svc.poligono("LOTE", id, null, null, a());
    }

    @DELETE
    @Path("fundos/{id}/poligono")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void quitarPoligonoFundo(@PathParam("id") UUID id) {
        svc.poligono("FUNDO", id, null, null, a());
    }

    @GET
    @Path("lotes/{id}/poligono")
    @Operation(summary = "Polígono del lote (GeoJSON) junto al de su fundo")
    public Map<String, Object> verPoligonoLote(@PathParam("id") UUID id) {
        return db.fila("""
                SELECT lot.lot_v_codigo AS "codigo", lot.lot_js_poligono AS "poligono", lot.lot_de_area_poligono_ha AS "areaHa",
                       lot.lot_v_poligono_archivo AS "archivo", fun.fun_v_nombre AS "fundo", fun.fun_js_poligono AS "poligonoFundo"
                FROM sch_organizacion.tm_lot_lote lot JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
                WHERE lot.lot_ui_id_lote = ?
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El lote"));
    }

    @GET
    @Path("fundos/{id}/poligono")
    @Operation(summary = "Polígono del fundo (GeoJSON) con los polígonos de sus lotes")
    public Map<String, Object> verPoligonoFundo(@PathParam("id") UUID id) {
        Map<String, Object> f = db.fila("""
                SELECT fun_v_nombre AS "nombre", fun_js_poligono AS "poligono", fun_de_area_poligono_ha AS "areaHa", fun_v_poligono_archivo AS "archivo"
                FROM sch_organizacion.tm_fun_fundo WHERE fun_ui_id_fundo = ?
                """, id).orElseThrow(() -> NegocioException.noEncontrado("El fundo"));
        f.put("lotes", db.filas("""
                SELECT lot_v_codigo AS "codigo", lot_js_poligono AS "poligono", lot_de_area_poligono_ha AS "areaHa"
                FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_fundo = ? AND lot_bo_flg_eliminacion = FALSE AND lot_de_area_poligono_ha > 0
                ORDER BY lot_v_codigo
                """, id));
        return f;
    }

    // ------------------------------------------------------------------ campañas

    @GET
    @Path("campanias")
    public List<Map<String, Object>> campanias() {
        return db.filas("""
                SELECT cam.cam_ui_id_campania AS "id", cam.cam_v_codigo AS "codigo", cam.cam_v_nombre AS "nombre",
                       cul.cul_v_codigo AS "cultivoCodigo", cul.cul_v_nombre AS "cultivoNombre",
                       cam.cam_d_fecha_inicio AS "fechaInicio", cam.cam_d_fecha_fin AS "fechaFin", cam.cam_v_estado AS "estado",
                       (SELECT COUNT(1) FROM sch_campania.tm_lca_lote_campania lca
                         WHERE lca.lca_ui_id_campania = cam.cam_ui_id_campania AND lca.lca_bo_flg_eliminacion = FALSE) AS "lotes",
                       (SELECT COALESCE(SUM(lot.lot_de_area_ha), 0) FROM sch_campania.tm_lca_lote_campania lca
                          JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
                         WHERE lca.lca_ui_id_campania = cam.cam_ui_id_campania AND lca.lca_bo_flg_eliminacion = FALSE) AS "haTotales",
                       (SELECT COALESCE(SUM(lca.lca_de_area_productiva_ha), 0) FROM sch_campania.tm_lca_lote_campania lca
                         WHERE lca.lca_ui_id_campania = cam.cam_ui_id_campania AND lca.lca_bo_flg_eliminacion = FALSE) AS "haProductivas"
                FROM sch_campania.tm_cam_campania cam
                JOIN sch_catalogo.tm_cul_cultivo cul ON cul.cul_ui_id_cultivo = cam.cam_ui_id_cultivo
                WHERE cam.cam_bo_flg_eliminacion = FALSE
                ORDER BY cam.cam_d_fecha_inicio DESC, cul.cul_v_nombre
                """);
    }

    public record CampaniaBody(String cultivo, String codigo, String nombre, LocalDate fechaInicio, LocalDate fechaFin, String estado) {
    }

    @POST
    @Path("campanias")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public Map<String, Object> crearCampania(CampaniaBody b) {
        UUID cul = (UUID) svc.cultivo(b.cultivo()).get("id");
        return Map.of("id", svc.campania(cul, b.codigo(), b.nombre(), b.fechaInicio(), b.fechaFin(), a()));
    }

    @PUT
    @Path("campanias/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void actualizarCampania(@PathParam("id") UUID id, CampaniaBody b) {
        svc.actualizarCampania(id, b.cultivo(), b.codigo(), b.nombre(), b.fechaInicio(), b.fechaFin(), b.estado(), a());
    }

    @GET
    @Path("campanias/{id}/lotes")
    @Operation(summary = "Lotes configurados en una campaña")
    public List<Map<String, Object>> lotesCampania(@PathParam("id") UUID campania) {
        return db.filas("""
                SELECT lca.lca_ui_id_lote_campania AS "id", lot.lot_ui_id_lote AS "loteId", lot.lot_v_codigo AS "lote",
                       lot.lot_js_codigos_anteriores AS "codigosAnteriores", lot.lot_v_centro_costo AS "centroCosto",
                       fun.fun_ui_id_fundo AS "fundoId", fun.fun_v_nombre AS "fundo",
                       sec.sec_ui_id_sector AS "sectorId", sec.sec_v_codigo AS "sectorCodigo", sec.sec_v_nombre AS "sector",
                       sis.sis_ui_id_sistema AS "sistemaId", sis.sis_v_nombre AS "sistema",
                       var.var_ui_id_variedad AS "variedadId", var.var_v_nombre AS "variedad", var.var_v_color AS "variedadColor",
                       por.por_ui_id_portainjerto AS "portainjertoId", por.por_v_nombre AS "portainjerto",
                       lot.lot_de_area_ha AS "haTotales", lca.lca_de_area_productiva_ha AS "haProductivas",
                       lot.lot_d_fecha_plantacion AS "fechaPlantacion", lot.lot_bo_flg_activo AS "activo",
                       lot.lot_de_area_poligono_ha AS "areaPoligonoHa", lot.lot_v_poligono_archivo AS "poligonoArchivo",
                       lca.lca_i_plantas_totales AS "plantasTotales", lca.lca_si_anio_productivo AS "anioProductivo",
                       lca.lca_v_estado_productivo AS "estadoProductivo",
                       GREATEST(lca.lca_dt_fecha_modificacion, lot.lot_dt_fecha_modificacion) AS "modificadoEn",
                       CASE WHEN lca.lca_dt_fecha_modificacion >= lot.lot_dt_fecha_modificacion
                            THEN lca.lca_v_usuario_modificacion ELSE lot.lot_v_usuario_modificacion END AS "modificadoPor"
                FROM sch_campania.tm_lca_lote_campania lca
                JOIN sch_organizacion.tm_lot_lote lot ON lot.lot_ui_id_lote = lca.lca_ui_id_lote
                JOIN sch_organizacion.tm_fun_fundo fun ON fun.fun_ui_id_fundo = lot.lot_ui_id_fundo
                JOIN sch_organizacion.tm_sec_sector sec ON sec.sec_ui_id_sector = lot.lot_ui_id_sector
                JOIN sch_catalogo.tm_sis_sistema sis ON sis.sis_ui_id_sistema = lot.lot_ui_id_sistema
                JOIN sch_catalogo.tm_var_variedad var ON var.var_ui_id_variedad = lca.lca_ui_id_variedad
                JOIN sch_catalogo.tm_por_portainjerto por ON por.por_ui_id_portainjerto = lca.lca_ui_id_portainjerto
                WHERE lca.lca_ui_id_campania = ? AND lca.lca_bo_flg_eliminacion = FALSE AND lot.lot_bo_flg_eliminacion = FALSE
                ORDER BY fun.fun_v_nombre, sec.sec_v_codigo, lot.lot_v_codigo
                """, campania);
    }

    public record LoteCampaniaBody(UUID fundoId, UUID sectorId, String lote, String centroCosto, BigDecimal haTotales,
                                   BigDecimal haProductivas, UUID sistemaId, LocalDate fechaPlantacion, Boolean activo,
                                   UUID variedadId, UUID portainjertoId, Integer plantasTotales, Integer anioProductivo,
                                   String estadoProductivo) {
    }

    @POST
    @Path("campanias/{id}/lotes")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Crea (o actualiza) un lote y su configuración en la campaña")
    public Map<String, Object> crearLoteCampania(@PathParam("id") UUID campania, LoteCampaniaBody b) {
        if (b.fundoId() == null || b.variedadId() == null) {
            throw NegocioException.invalido("Indica fundo y variedad del lote.");
        }
        UUID sector = b.sectorId() != null ? b.sectorId() : svc.sector(b.fundoId(), "GENERAL", "", a());
        UUID lote = svc.lote(b.fundoId(), sector, b.lote(), b.haTotales(), a());
        svc.actualizarLote(lote, new MaestroServicio.CambioLote(null, null, null, null, b.fechaPlantacion(), b.activo(), b.sistemaId(), b.centroCosto()), a());
        return Map.of("id", svc.loteCampania(lote, campania, new ConfigLote(b.variedadId(), b.portainjertoId(),
                b.haProductivas() != null ? b.haProductivas() : b.haTotales(), b.plantasTotales(), b.anioProductivo(), b.estadoProductivo()), a()));
    }

    @PUT
    @Path("campanias/{id}/lotes/{lca}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Edita el lote y su configuración en la campaña, en una sola transacción")
    public Map<String, Object> actualizarLoteCampania(@PathParam("id") UUID campania, @PathParam("lca") UUID lca, LoteCampaniaBody b) {
        Map<String, Object> ex = db.fila("""
                SELECT lca_ui_id_lote AS "lote" FROM sch_campania.tm_lca_lote_campania
                WHERE lca_ui_id_lote_campania = ? AND lca_ui_id_campania = ? AND lca_bo_flg_eliminacion = FALSE
                """, lca, campania).orElseThrow(() -> NegocioException.noEncontrado("El lote de la campaña"));
        if (b.variedadId() == null) {
            throw NegocioException.invalido("Indica la variedad del lote.");
        }
        UUID lote = (UUID) ex.get("lote");
        // Orden para respetar ha productivas <= ha totales en cada paso (ambos pasos quedan en la bitácora):
        // si las productivas nuevas caben en las totales actuales, primero la campaña; si no, primero el lote.
        BigDecimal totalActual = (BigDecimal) db.fila("SELECT lot_de_area_ha AS \"a\" FROM sch_organizacion.tm_lot_lote WHERE lot_ui_id_lote = ?", lote)
                .orElseThrow().get("a");
        MaestroServicio.CambioLote cambio = new MaestroServicio.CambioLote(b.fundoId(), b.lote(), b.sectorId(), b.haTotales(), b.fechaPlantacion(),
                b.activo(), b.sistemaId(), b.centroCosto());
        ConfigLote config = new ConfigLote(b.variedadId(), b.portainjertoId(), b.haProductivas(), b.plantasTotales(), b.anioProductivo(),
                b.estadoProductivo());
        UUID id;
        if (b.haProductivas() == null || b.haProductivas().compareTo(totalActual) <= 0) {
            id = svc.loteCampania(lote, campania, config, a());
            svc.actualizarLote(lote, cambio, a());
        } else {
            svc.actualizarLote(lote, cambio, a());
            id = svc.loteCampania(lote, campania, config, a());
        }
        return Map.of("id", id);
    }

    @DELETE
    @Path("campanias/{id}/lotes/{lca}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    public void eliminarLoteCampania(@PathParam("id") UUID campania, @PathParam("lca") UUID lca) {
        svc.eliminarLoteCampania(lca, a());
    }

    // ------------------------------------------------------------------ bitácora

    @GET
    @Path("bitacora")
    @Operation(summary = "Historial de cambios del maestro, del más reciente al más antiguo")
    public Map<String, Object> bitacora(@QueryParam("entidad") String entidad, @QueryParam("registro") List<UUID> registros,
                                        @QueryParam("usuario") String usuario, @QueryParam("desde") LocalDate desde,
                                        @QueryParam("hasta") LocalDate hasta, @QueryParam("texto") String texto,
                                        @QueryParam("limite") Integer limite, @QueryParam("pagina") Integer pagina) {
        int lim = limite == null ? 100 : Math.max(1, Math.min(500, limite));
        int off = (pagina == null || pagina < 1 ? 0 : pagina - 1) * lim;
        String reg = registros == null || registros.isEmpty() ? null
                : String.join(",", registros.stream().map(UUID::toString).toList());
        String where = """
                WHERE (CAST(? AS varchar) IS NULL OR bit_v_entidad = ?)
                  AND (CAST(? AS varchar) IS NULL OR bit_ui_id_registro = ANY (STRING_TO_ARRAY(?, ',')::uuid[]))
                  AND (CAST(? AS varchar) IS NULL OR bit_v_usuario_creacion = ?)
                  AND (CAST(? AS date) IS NULL OR bit_dt_fecha_creacion >= CAST(? AS date))
                  AND (CAST(? AS date) IS NULL OR bit_dt_fecha_creacion < CAST(? AS date) + 1)
                  AND (CAST(? AS varchar) IS NULL OR bit_v_descripcion ILIKE '%' || ? || '%')
                  AND bit_bo_flg_eliminacion = FALSE
                """;
        String ent = entidad == null || entidad.isBlank() ? null : entidad;
        String usr = usuario == null || usuario.isBlank() ? null : usuario;
        String txt = texto == null || texto.isBlank() ? null : texto.trim();
        Object[] p = {ent, ent, reg, reg, usr, usr, desde, desde, hasta, hasta, txt, txt};
        long total = ((Number) db.fila("SELECT COUNT(1) AS \"n\" FROM sch_auditoria.ta_bit_bitacora " + where, p).get().get("n")).longValue();
        Object[] q = java.util.Arrays.copyOf(p, p.length + 2);
        q[p.length] = lim;
        q[p.length + 1] = off;
        List<Map<String, Object>> filas = db.filas("""
                SELECT bit_ui_id_bitacora AS "id", bit_dt_fecha_creacion AS "fecha", bit_v_usuario_creacion AS "usuario",
                       bit_v_ip AS "ip", bit_v_origen AS "origen", bit_v_operacion AS "operacion", bit_v_entidad AS "entidad",
                       bit_ui_id_registro AS "registro", bit_v_descripcion AS "descripcion", bit_js_antes AS "antes",
                       bit_js_despues AS "despues", bit_js_campos AS "campos"
                FROM sch_auditoria.ta_bit_bitacora
                """ + where + " ORDER BY bit_dt_fecha_creacion DESC, bit_ui_id_bitacora DESC LIMIT ? OFFSET ?", q);
        return Map.of("total", total, "filas", filas);
    }

    @GET
    @Path("bitacora/usuarios")
    public List<Map<String, Object>> usuariosBitacora() {
        return db.filas("""
                SELECT bit_v_usuario_creacion AS "usuario", COUNT(1) AS "cambios", MAX(bit_dt_fecha_creacion) AS "ultimo"
                FROM sch_auditoria.ta_bit_bitacora WHERE bit_bo_flg_eliminacion = FALSE
                GROUP BY bit_v_usuario_creacion ORDER BY MAX(bit_dt_fecha_creacion) DESC
                """);
    }

    @POST
    @Path("admin/republicar")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Vuelve a publicar todo el maestro en Kafka (para reconstruir réplicas)")
    public Map<String, Object> republicar() {
        return Map.of("eventos", eventos.republicarTodo(ctx.usuario(), ctx.ip()));
    }

    @GET
    @Path("yo")
    @Operation(summary = "Usuario y roles del token")
    public Map<String, Object> yo() {
        return Map.of("usuario", ctx.usuario(), "roles", new ArrayList<>(identidad.getRoles()));
    }

    @Inject
    io.quarkus.security.identity.SecurityIdentity identidad;
}
