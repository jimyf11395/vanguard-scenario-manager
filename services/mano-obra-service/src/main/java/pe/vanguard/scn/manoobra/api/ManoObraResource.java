package pe.vanguard.scn.manoobra.api;

import io.quarkus.security.identity.SecurityIdentity;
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
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import pe.vanguard.scn.manoobra.comun.Contexto;
import pe.vanguard.scn.manoobra.comun.Db;
import pe.vanguard.scn.manoobra.comun.Roles;
import pe.vanguard.scn.manoobra.dominio.CatalogoServicio;
import pe.vanguard.scn.manoobra.dominio.CatalogoServicio.Auditor;
import pe.vanguard.scn.manoobra.dominio.ProyeccionServicio;
import pe.vanguard.scn.manoobra.comun.NegocioException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * API del módulo de mano de obra. Catálogos propios (áreas y labores) y consulta de fundos, lotes y campañas
 * replicados desde el maestro agrícola (solo lectura: se editan en el maestro).
 */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({Roles.CONSULTA, Roles.PLANIFICADOR, Roles.APROBADOR, Roles.ADMIN_MAESTRO, Roles.ADMIN_MANO_OBRA})
public class ManoObraResource {

    @Inject
    Db db;
    @Inject
    CatalogoServicio svc;
    @Inject
    ProyeccionServicio proyecciones;
    @Inject
    Contexto ctx;
    @Inject
    SecurityIdentity identidad;

    private Auditor a() {
        return new Auditor(ctx.usuario(), ctx.ip());
    }

    @GET
    @Path("yo")
    @Tag(name = "Sesión")
    public Map<String, Object> yo() {
        return Map.of("usuario", ctx.usuario(), "roles", new ArrayList<>(identidad.getRoles()));
    }

    // ------------------------------------------------------------------ áreas

    @GET
    @Path("areas")
    @Tag(name = "Catálogos")
    public List<Map<String, Object>> areas() {
        return db.filas("""
                SELECT a.are_ui_id_area_labor AS "id", a.are_v_codigo AS "codigo", a.are_v_nombre AS "nombre", a.are_bo_flg_usa_lote AS "usaLote",
                       (SELECT COUNT(1) FROM sch_catalogo.tm_lab_labor l WHERE l.lab_ui_id_area_labor = a.are_ui_id_area_labor
                          AND l.lab_bo_flg_eliminacion = FALSE) AS "labores"
                FROM sch_catalogo.tm_are_area_labor a WHERE a.are_bo_flg_eliminacion = FALSE ORDER BY a.are_v_nombre
                """);
    }

    public record AreaBody(String codigo, String nombre, Boolean usaLote) {
    }

    @POST
    @Path("areas")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public Map<String, Object> crearArea(AreaBody b) {
        return Map.of("id", svc.guardarArea(null, b.codigo(), b.nombre(), b.usaLote(), a()));
    }

    @PUT
    @Path("areas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public void actualizarArea(@PathParam("id") UUID id, AreaBody b) {
        svc.guardarArea(id, b.codigo(), b.nombre(), b.usaLote(), a());
    }

    @DELETE
    @Path("areas/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public void eliminarArea(@PathParam("id") UUID id) {
        svc.eliminarArea(id, a());
    }

    // ------------------------------------------------------------------ labores

    @GET
    @Path("labores")
    @Tag(name = "Catálogos")
    @Operation(summary = "Labores de campo y packing")
    public List<Map<String, Object>> labores() {
        return db.filas("""
                SELECT l.lab_ui_id_labor AS "id", l.lab_v_codigo AS "codigo", l.lab_v_nombre AS "nombre",
                       a.are_ui_id_area_labor AS "areaId", a.are_v_nombre AS "area", a.are_bo_flg_usa_lote AS "usaLote",
                       l.lab_v_unidad_rendimiento AS "unidadRendimiento", l.lab_v_descripcion AS "descripcion",
                       l.lab_v_usuario_modificacion AS "modificadoPor", l.lab_dt_fecha_modificacion AS "modificadoEn"
                FROM sch_catalogo.tm_lab_labor l JOIN sch_catalogo.tm_are_area_labor a ON a.are_ui_id_area_labor = l.lab_ui_id_area_labor
                WHERE l.lab_bo_flg_eliminacion = FALSE ORDER BY a.are_v_nombre, l.lab_v_nombre
                """);
    }

    public record LaborBody(UUID areaId, String codigo, String nombre, String unidadRendimiento, String descripcion) {
    }

    @POST
    @Path("labores")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public Map<String, Object> crearLabor(LaborBody b) {
        return Map.of("id", svc.guardarLabor(null, b.areaId(), b.codigo(), b.nombre(), b.unidadRendimiento(), b.descripcion(), a()));
    }

    @PUT
    @Path("labores/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public void actualizarLabor(@PathParam("id") UUID id, LaborBody b) {
        svc.guardarLabor(id, b.areaId(), b.codigo(), b.nombre(), b.unidadRendimiento(), b.descripcion(), a());
    }

    @DELETE
    @Path("labores/{id}")
    @Transactional
    @RolesAllowed(Roles.ADMIN_MANO_OBRA)
    @Tag(name = "Catálogos")
    public void eliminarLabor(@PathParam("id") UUID id) {
        svc.eliminarLabor(id, a());
    }

    // ------------------------------------------------------------------ del maestro agrícola (réplica, solo lectura)

    @GET
    @Path("campanias")
    @Tag(name = "Maestro agrícola (réplica)")
    public List<Map<String, Object>> campanias() {
        return db.filas("""
                SELECT rcp.rcp_ui_id_campania AS "id", rcp.rcp_v_codigo AS "codigo", rcp.rcp_v_nombre AS "nombre",
                       rcp.rcp_v_cultivo_codigo AS "cultivoCodigo", rcp.rcp_v_cultivo_nombre AS "cultivoNombre",
                       rcp.rcp_d_fecha_inicio AS "fechaInicio", rcp.rcp_d_fecha_fin AS "fechaFin", rcp.rcp_v_etiqueta_sector AS "etiquetaSector",
                       (SELECT COUNT(1) FROM sch_replica.tm_rlc_lote_campania rlc WHERE rlc.rlc_ui_id_campania = rcp.rcp_ui_id_campania
                          AND rlc.rlc_bo_flg_eliminacion = FALSE) AS "lotes",
                       rcp.rcp_dt_fecha_modificacion AS "sincronizadoEn"
                FROM sch_replica.tm_rcp_campania rcp WHERE rcp.rcp_bo_flg_eliminacion = FALSE ORDER BY rcp.rcp_d_fecha_inicio DESC, rcp.rcp_v_cultivo_nombre
                """);
    }

    @GET
    @Path("lotes")
    @Tag(name = "Maestro agrícola (réplica)")
    @Operation(summary = "Fundos y lotes de una campaña, tal como llegan del maestro agrícola")
    public List<Map<String, Object>> lotes(@QueryParam("campania") UUID campania) {
        return db.filas("""
                SELECT rlc_ui_id_lote_campania AS "id", rlc_v_fundo_codigo AS "fundoCodigo", rlc_v_fundo_nombre AS "fundo",
                       rlc_v_sector_codigo AS "sectorCodigo", rlc_v_lote_codigo AS "lote", rlc_de_area_ha AS "haProductivas",
                       rlc_v_variedad_nombre AS "variedad", rlc_si_anio_productivo AS "anioProductivo",
                       rlc_js_codigos_anteriores AS "codigosAnteriores", rlc_dt_fecha_modificacion AS "sincronizadoEn"
                FROM sch_replica.tm_rlc_lote_campania
                WHERE rlc_ui_id_campania = ? AND rlc_bo_flg_eliminacion = FALSE
                ORDER BY rlc_v_fundo_nombre, rlc_v_sector_codigo, rlc_v_lote_codigo
                """, campania);
    }

    // ------------------------------------------------------------------ proyecciones de mano de obra

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @GET
    @Path("plantilla")
    @Produces(XLSX)
    @Tag(name = "Proyecciones")
    @Operation(summary = "Plantilla Excel con las labores, los lotes y las semanas de la campaña")
    public Response plantilla(@QueryParam("campania") UUID campania) throws Exception {
        Map<String, Object> cam = proyecciones.campania(campania);
        return Response.ok(proyecciones.plantilla(campania))
                .header("Content-Disposition", "attachment; filename=\"plantilla_mano_obra_" + cam.get("cultivoCodigo") + "_" + cam.get("codigo") + ".xlsx\"").build();
    }

    private static java.nio.file.Path archivo(FileUpload f) {
        if (f == null) {
            throw NegocioException.invalido("Adjunta el Excel en el campo 'archivo'.");
        }
        String n = f.fileName() == null ? "" : f.fileName().toLowerCase();
        if (!n.endsWith(".xlsx") && !n.endsWith(".xlsm")) {
            throw NegocioException.invalido("El archivo debe ser un Excel .xlsx.");
        }
        return f.uploadedFile();
    }

    @POST
    @Path("proyecciones/validar")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Proyecciones")
    @Operation(summary = "Lee el Excel y lo valida contra las labores y los lotes de la campaña. No guarda nada.")
    public Map<String, Object> validar(@RestForm("archivo") FileUpload f, @RestForm("campania") UUID campania, @RestForm("hoja") String hoja) throws Exception {
        return proyecciones.resumen(proyecciones.leer(archivo(f), hoja, campania));
    }

    @POST
    @Path("proyecciones")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Proyecciones")
    @Operation(summary = "Lee, valida y guarda la proyección en BORRADOR")
    public Map<String, Object> guardar(@RestForm("archivo") FileUpload f, @RestForm("campania") UUID campania, @RestForm("hoja") String hoja,
                                       @RestForm("tipo") String tipo, @RestForm("fechaCorte") String fechaCorte,
                                       @RestForm("nombreOrigen") String nombreOrigen) throws Exception {
        ProyeccionServicio.Lectura r = proyecciones.leer(archivo(f), hoja, campania);
        LocalDate corte;
        try {
            corte = fechaCorte == null || fechaCorte.isBlank() ? LocalDate.now() : LocalDate.parse(fechaCorte);
        } catch (Exception e) {
            throw NegocioException.invalido("La fecha de corte debe tener el formato aaaa-mm-dd.");
        }
        UUID id = proyecciones.guardar(r, new ProyeccionServicio.Cabecera(campania, tipo, corte, nombreOrigen, f.fileName()), a());
        return Map.of("id", id);
    }

    @GET
    @Path("proyecciones")
    @Tag(name = "Proyecciones")
    public List<Map<String, Object>> proyecciones(@QueryParam("campania") UUID campania) {
        return proyecciones.listar(campania);
    }

    @GET
    @Path("proyecciones/{id}")
    @Tag(name = "Proyecciones")
    @Operation(summary = "Proyección con su serie semanal por labor y lote")
    public Map<String, Object> proyeccion(@PathParam("id") UUID id) {
        return proyecciones.detalle(id);
    }

    @GET
    @Path("proyecciones/{id}/exportar")
    @Produces(XLSX)
    @Tag(name = "Proyecciones")
    public Response exportar(@PathParam("id") UUID id) throws Exception {
        return Response.ok(proyecciones.exportar(id))
                .header("Content-Disposition", "attachment; filename=\"proyeccion_mano_obra.xlsx\"").build();
    }

    public record EstadoBody(String estado, String comentario) {
    }

    @POST
    @Path("proyecciones/{id}/estado")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed({Roles.PLANIFICADOR, Roles.APROBADOR})
    @Tag(name = "Proyecciones")
    @Operation(summary = "Publica, archiva o devuelve a borrador. Publicar requiere el rol aprobador.")
    public void estado(@PathParam("id") UUID id, EstadoBody b) {
        if (b != null && "PUBLICADO".equalsIgnoreCase(b.estado()) && !identidad.hasRole(Roles.APROBADOR)) {
            throw new NegocioException(403, "Solo el rol aprobador puede publicar.");
        }
        proyecciones.cambiarEstado(id, b == null ? null : b.estado(), b == null ? null : b.comentario(), a());
    }

    // ------------------------------------------------------------------ bitácora

    @GET
    @Path("bitacora")
    @Tag(name = "Bitácora")
    public List<Map<String, Object>> bitacora(@QueryParam("registro") UUID registro) {
        return db.filas("""
                SELECT bit_ui_id_bitacora AS "id", bit_dt_fecha_creacion AS "fecha", bit_v_usuario_creacion AS "usuario", bit_v_ip AS "ip",
                       bit_v_origen AS "origen", bit_v_operacion AS "operacion", bit_v_entidad AS "entidad", bit_ui_id_registro AS "registro",
                       bit_v_descripcion AS "descripcion", bit_js_antes AS "antes", bit_js_despues AS "despues", bit_js_campos AS "campos"
                FROM sch_auditoria.ta_bit_bitacora
                WHERE (CAST(? AS uuid) IS NULL OR bit_ui_id_registro = ?) AND bit_bo_flg_eliminacion = FALSE
                ORDER BY bit_dt_fecha_creacion DESC LIMIT 300
                """, registro, registro);
    }
}
