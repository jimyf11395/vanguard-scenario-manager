package pe.vanguard.scn.proyecciones.api;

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
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import pe.vanguard.scn.proyecciones.comun.Contexto;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.NegocioException;
import pe.vanguard.scn.proyecciones.comun.Roles;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio.Auditor;
import pe.vanguard.scn.proyecciones.dominio.EscenarioServicio.NuevoAjuste;
import pe.vanguard.scn.proyecciones.dominio.FactorServicio;
import pe.vanguard.scn.proyecciones.dominio.FactorServicio.NuevoFactor;
import pe.vanguard.scn.proyecciones.dominio.IaServicio;
import pe.vanguard.scn.proyecciones.dominio.ImportacionServicio;
import pe.vanguard.scn.proyecciones.dominio.ImportacionServicio.Solicitud;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({Roles.CONSULTA, Roles.PLANIFICADOR, Roles.APROBADOR, Roles.ADMIN_MAESTRO, Roles.ADMIN_REGLAS})
public class ProyeccionesResource {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Inject
    Db db;
    @Inject
    ImportacionServicio importaciones;
    @Inject
    EscenarioServicio escenarios;
    @Inject
    FactorServicio factores;
    @Inject
    IaServicio ia;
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

    // ------------------------------------------------------------------ referencia

    @GET
    @Path("campanias")
    @Tag(name = "Referencia")
    @Operation(summary = "Campañas disponibles (réplica del maestro)")
    public List<Map<String, Object>> campanias() {
        return escenarios.campanias();
    }

    @GET
    @Path("plantillas")
    @Tag(name = "Referencia")
    @Operation(summary = "Formatos de Excel aceptados")
    public List<Map<String, Object>> plantillas() {
        return db.filas("""
                SELECT pla_v_codigo AS "codigo", pla_v_nombre AS "nombre", pla_v_cultivo_codigo AS "cultivo",
                       pla_v_etapa_captura AS "etapa", pla_v_unidad_captura AS "unidad", pla_v_hoja_sugerida AS "hojaSugerida",
                       pla_v_descripcion AS "descripcion"
                FROM sch_importacion.tm_pla_plantilla_importacion WHERE pla_bo_flg_eliminacion = FALSE ORDER BY pla_v_codigo
                """);
    }

    @GET
    @Path("plantillas/ESTANDAR_V1/descargar")
    @Produces(XLSX)
    @Tag(name = "Referencia")
    @Operation(summary = "Plantilla estándar con los lotes y semanas de la campaña")
    public Response plantillaEstandar(@QueryParam("campania") UUID campania, @QueryParam("etapa") String etapa) throws Exception {
        if (campania == null) {
            throw NegocioException.invalido("Indica la campaña.");
        }
        return Response.ok(escenarios.plantillaEstandar(campania, etapa))
                .header("Content-Disposition", "attachment; filename=\"plantilla_estandar_proyeccion.xlsx\"").build();
    }

    @GET
    @Path("factores")
    @Tag(name = "Referencia")
    @Operation(summary = "Factores de conversión entre etapas")
    public List<Map<String, Object>> factores() {
        return db.filas("""
                SELECT fco_v_cultivo_codigo AS "cultivo", fco_v_etapa_origen AS "origen", fco_v_etapa_destino AS "destino",
                       fco_de_factor AS "factor", fco_v_descripcion AS "descripcion"
                FROM sch_regla.tm_fco_factor_conversion WHERE fco_bo_flg_eliminacion = FALSE ORDER BY 1, 2
                """);
    }

    // ------------------------------------------------------------------ importación

    @POST
    @Path("archivos")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Importación")
    @Operation(summary = "Sube un Excel y devuelve sus hojas")
    public Map<String, Object> subir(@RestForm("archivo") FileUpload archivo) throws Exception {
        if (archivo == null) {
            throw NegocioException.invalido("Adjunta el archivo en el campo 'archivo'.");
        }
        return importaciones.registrarArchivo(archivo.uploadedFile(), archivo.fileName(), archivo.contentType(), a());
    }

    @POST
    @Path("importaciones")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Importación")
    @Operation(summary = "Lee una hoja, valida contra el maestro y crea el escenario en BORRADOR")
    public Map<String, Object> procesar(Solicitud s) throws Exception {
        return importaciones.procesar(s, a());
    }

    @GET
    @Path("importaciones/{id}")
    @Tag(name = "Importación")
    public Map<String, Object> importacion(@PathParam("id") UUID id) {
        return importaciones.detalle(id);
    }

    @GET
    @Path("importaciones/{id}/filas")
    @Tag(name = "Importación")
    @Operation(summary = "Filas leídas con su resultado de validación")
    public List<Map<String, Object>> filas(@PathParam("id") UUID id, @QueryParam("severidad") String severidad) {
        return importaciones.filas(id, severidad == null || severidad.isBlank() ? null : severidad.toUpperCase());
    }

    @POST
    @Path("importaciones/{id}/confirmar")
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Importación")
    @Operation(summary = "Carga las filas válidas en el escenario y lo pasa a VALIDADO")
    public Map<String, Object> confirmar(@PathParam("id") UUID id) {
        return importaciones.confirmar(id, a());
    }

    @POST
    @Path("importaciones/{id}/descartar")
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Importación")
    public Map<String, Object> descartar(@PathParam("id") UUID id) {
        return importaciones.descartar(id, a());
    }

    // ------------------------------------------------------------------ escenarios

    @GET
    @Path("escenarios")
    @Tag(name = "Escenarios")
    public List<Map<String, Object>> escenarios(@QueryParam("campania") UUID campania, @QueryParam("archivados") boolean archivados) {
        return escenarios.listar(campania, archivados);
    }

    @GET
    @Path("escenarios/{id}")
    @Tag(name = "Escenarios")
    public Map<String, Object> escenario(@PathParam("id") UUID id) {
        return escenarios.detalle(id);
    }

    @GET
    @Path("escenarios/{id}/curva")
    @Tag(name = "Simulador")
    @Operation(summary = "Curva semanal agrupada por fundo, sector, variedad y año productivo, original y ajustada")
    public Map<String, Object> curva(@PathParam("id") UUID id) {
        return escenarios.curva(id);
    }

    @POST
    @Path("escenarios/{id}/ajustes")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Simulador")
    @Operation(summary = "Registra un ajuste del simulador, recalcula por lote y devuelve la curva")
    public Map<String, Object> ajustar(@PathParam("id") UUID id, NuevoAjuste b) {
        return escenarios.ajustar(id, b, a());
    }

    // ------------------------------------------------------------------ factores externos e IA

    @GET
    @Path("escenarios/{id}/factores/contexto")
    @Tag(name = "Factores")
    @Operation(summary = "Catálogo de factores con valores de partida del cultivo y lotes con sus fechas de poda")
    public Map<String, Object> contextoFactores(@PathParam("id") UUID id) {
        Map<String, Object> m = new java.util.LinkedHashMap<>(factores.contexto(id));
        m.put("ia", ia.estado());
        return m;
    }

    @POST
    @Path("escenarios/{id}/factores")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Factores")
    @Operation(summary = "Agrega un factor (clima, ENOS, huelga, poda por lote...), recalcula por lote y devuelve la curva")
    public Map<String, Object> crearFactor(@PathParam("id") UUID id, NuevoFactor b) {
        return factores.crear(id, b, a());
    }

    @PUT
    @Path("escenarios/{id}/factores/{factor}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Factores")
    @Operation(summary = "Cambia un factor (también para activarlo o desactivarlo) y devuelve la curva")
    public Map<String, Object> actualizarFactor(@PathParam("id") UUID id, @PathParam("factor") UUID factor, NuevoFactor b) {
        return factores.actualizar(id, factor, b, a());
    }

    @DELETE
    @Path("escenarios/{id}/factores/{factor}")
    @Transactional
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Factores")
    @Operation(summary = "Quita un factor (eliminación lógica) y devuelve la curva")
    public Map<String, Object> eliminarFactor(@PathParam("id") UUID id, @PathParam("factor") UUID factor) {
        return factores.eliminar(id, factor, a());
    }

    public record Candidatos(List<NuevoFactor> factores, UUID excluir) {
    }

    @POST
    @Path("escenarios/{id}/factores/simular")
    @Consumes(MediaType.APPLICATION_JSON)
    @Tag(name = "Factores")
    @Operation(summary = "Calcula sin guardar cómo quedaría la curva con factores candidatos")
    public Map<String, Object> simularFactores(@PathParam("id") UUID id, Candidatos c) {
        return factores.simular(id, c == null || c.factores() == null ? List.of() : c.factores(), c == null ? null : c.excluir());
    }

    public record ConsultaIa(String consulta, Boolean busquedaWeb, Boolean avanzado) {
    }

    @POST
    @Path("escenarios/{id}/factores/ia")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed(Roles.PLANIFICADOR)
    @Tag(name = "Factores")
    @Operation(summary = "Pide al asistente de IA factores propuestos para el escenario; no aplica nada")
    public Map<String, Object> sugerirIa(@PathParam("id") UUID id, ConsultaIa c) {
        return ia.sugerir(id, c == null ? "" : c.consulta(), c != null && Boolean.TRUE.equals(c.busquedaWeb()),
                c != null && Boolean.TRUE.equals(c.avanzado()), a());
    }

    @GET
    @Path("escenarios/{id}/factores/ia")
    @Tag(name = "Factores")
    @Operation(summary = "Últimas consultas al asistente de IA del escenario")
    public List<Map<String, Object>> historialIa(@PathParam("id") UUID id) {
        return ia.historial(id);
    }

    @GET
    @Path("escenarios/{id}/factores/ia/{sugerencia}")
    @Tag(name = "Factores")
    @Operation(summary = "Vuelve a abrir una consulta anterior al asistente con sus propuestas, sin volver a llamar al modelo")
    public Map<String, Object> abrirIa(@PathParam("id") UUID id, @PathParam("sugerencia") UUID sugerencia) {
        return ia.abrir(id, sugerencia);
    }

    public record Comentario(String comentario) {
    }

    @POST
    @Path("escenarios/{id}/publicar")
    @Transactional
    @RolesAllowed(Roles.APROBADOR)
    @Tag(name = "Escenarios")
    public Map<String, Object> publicar(@PathParam("id") UUID id, Comentario c) {
        return escenarios.publicar(id, c == null ? "" : c.comentario(), a());
    }

    @POST
    @Path("escenarios/{id}/archivar")
    @Transactional
    @RolesAllowed(Roles.APROBADOR)
    @Tag(name = "Escenarios")
    public Map<String, Object> archivar(@PathParam("id") UUID id, Comentario c) {
        return escenarios.archivar(id, c == null ? "" : c.comentario(), a());
    }

    @GET
    @Path("escenarios/{id}/exportar")
    @Produces(XLSX)
    @Tag(name = "Escenarios")
    @Operation(summary = "Exporta el escenario en el formato estándar (reimportable)")
    public Response exportar(@PathParam("id") UUID id) throws Exception {
        Map<String, Object> e = escenarios.detalle(id);
        String nombre = ((String) e.get("nombre")).replaceAll("[^A-Za-z0-9-]+", "_");
        return Response.ok(escenarios.exportar(id))
                .header("Content-Disposition", "attachment; filename=\"" + e.get("cultivoCodigo") + "_" + nombre + ".xlsx\"").build();
    }
}
