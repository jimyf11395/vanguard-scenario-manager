package pe.vanguard.scn.maestro.api;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import pe.vanguard.scn.maestro.comun.Contexto;
import pe.vanguard.scn.maestro.comun.Excel;
import pe.vanguard.scn.maestro.comun.NegocioException;
import pe.vanguard.scn.maestro.comun.Roles;
import pe.vanguard.scn.maestro.comun.Textos;
import pe.vanguard.scn.maestro.dominio.MaestroServicio;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.Auditor;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.CambioLote;
import pe.vanguard.scn.maestro.dominio.MaestroServicio.ConfigLote;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Carga masiva del maestro desde Excel (hojas "lotes", "variedades" y "alias_variedad").
 * Es idempotente: re-subir el mismo archivo actualiza en lugar de duplicar, y la bitácora solo registra cambios reales.
 */
@Path("cargas-masivas")
@Tag(name = "Carga masiva del maestro")
public class CargaMasivaResource {

    static final String[] COLUMNAS = {"cultivo", "campania", "campania_inicio", "campania_fin", "fundo_codigo", "fundo_nombre",
            "sector_codigo", "sector_nombre", "lote", "codigos_anteriores", "centro_costo", "ha_totales", "ha_productivas", "sistema",
            "variedad", "portainjerto", "anio_productivo", "estado_productivo", "plantas_totales"};
    static final String[] COLUMNAS_VARIEDAD = {"cultivo", "codigo", "nombre", "color", "casa_genetica"};

    @Inject
    MaestroServicio svc;
    @Inject
    Contexto ctx;

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    @RolesAllowed(Roles.ADMIN_MAESTRO)
    @Operation(summary = "Carga o actualiza campañas, fundos, sectores, lotes, variedades, casas genéticas y alias")
    public Map<String, Object> cargar(@RestForm("archivo") FileUpload archivo) throws Exception {
        if (archivo == null) {
            throw NegocioException.invalido("Adjunta el archivo Excel en el campo 'archivo'.");
        }
        Auditor a = new Auditor(ctx.usuario(), ctx.ip(), "CARGA_MASIVA");
        List<Map<String, Object>> errores = new ArrayList<>();
        Map<String, Integer> cuenta = new LinkedHashMap<>();
        Map<String, UUID> cache = new HashMap<>();
        try (InputStream in = Files.newInputStream(archivo.uploadedFile()); Workbook wb = WorkbookFactory.create(in)) {
            Sheet hv = wb.getSheet("variedades");
            if (hv != null) {
                Map<String, Integer> h = Excel.encabezados(hv, 0);
                for (int i = 1; i <= hv.getLastRowNum(); i++) {
                    Row r = hv.getRow(i);
                    String nombre = Excel.texto(r, h.get("nombre"));
                    if (nombre.isEmpty()) {
                        continue;
                    }
                    try {
                        UUID cul = (UUID) svc.cultivo(Excel.texto(r, h.get("cultivo"))).get("id");
                        UUID var = svc.variedad(cul, nombre, Excel.texto(r, h.get("codigo")), a);
                        String casa = Excel.texto(r, h.get("casagenetica"));
                        UUID casaId = casa.isEmpty() ? null : cache.computeIfAbsent("cge:" + casa.toLowerCase(), k -> svc.casaGenetica(null, casa, a));
                        String color = Excel.texto(r, h.get("color"));
                        svc.actualizarVariedad(var, null, null, null, color.isEmpty() ? null : color, casaId, a);
                        cuenta.merge("variedades", 1, Integer::sum);
                    } catch (NegocioException e) {
                        errores.add(Map.of("hoja", "variedades", "fila", i + 1, "mensaje", e.getMessage()));
                    }
                }
            }
            Sheet hoja = wb.getSheet("lotes");
            if (hoja == null) {
                throw NegocioException.invalido("El archivo no tiene la hoja 'lotes'. Descarga la plantilla para ver el formato.");
            }
            Map<String, Integer> h = Excel.encabezados(hoja, 0);
            if (!h.containsKey("hatotales") && h.containsKey("areaha")) {
                h.put("hatotales", h.get("areaha")); // plantilla anterior
            }
            for (String col : new String[]{"cultivo", "campania", "campania_inicio", "campania_fin", "fundo_nombre", "lote", "ha_totales", "variedad"}) {
                if (!h.containsKey(Textos.normalizar(col))) {
                    throw NegocioException.invalido("Falta la columna '" + col + "' en la hoja 'lotes'.");
                }
            }
            for (int i = 1; i <= hoja.getLastRowNum(); i++) {
                Row r = hoja.getRow(i);
                String lote = Excel.texto(r, h.get("lote"));
                if (lote.isEmpty()) {
                    continue;
                }
                try {
                    String cultivo = Excel.texto(r, h.get("cultivo"));
                    UUID cul = cache.computeIfAbsent("cul:" + cultivo, k -> (UUID) svc.cultivo(cultivo).get("id"));
                    String camCod = Excel.texto(r, h.get("campania"));
                    LocalDate ini = Excel.fecha(r, h.get("campaniainicio"));
                    LocalDate fin = Excel.fecha(r, h.get("campaniafin"));
                    UUID cam = cache.computeIfAbsent("cam:" + cul + camCod, k -> {
                        cuenta.merge("campanias", 1, Integer::sum);
                        return svc.campania(cul, camCod, "", ini, fin, a);
                    });
                    String funNom = Excel.texto(r, h.get("fundonombre"));
                    String funCod = Excel.texto(r, h.get("fundocodigo"));
                    UUID fun = cache.computeIfAbsent("fun:" + cul + funCod + funNom, k -> {
                        cuenta.merge("fundos", 1, Integer::sum);
                        return svc.fundo(cul, funCod, funNom, a);
                    });
                    String secCod = Excel.texto(r, h.get("sectorcodigo"));
                    String secNom = Excel.texto(r, h.get("sectornombre"));
                    UUID sec = cache.computeIfAbsent("sec:" + fun + secCod, k -> {
                        cuenta.merge("sectores", 1, Integer::sum);
                        return svc.sector(fun, secCod, secNom, a);
                    });
                    String varNom = Excel.texto(r, h.get("variedad"));
                    UUID var = cache.computeIfAbsent("var:" + cul + Textos.normalizar(varNom), k -> svc.variedad(cul, varNom, null, a));
                    String porNom = Excel.texto(r, h.get("portainjerto"));
                    UUID por = cache.computeIfAbsent("por:" + cul + porNom, k -> svc.catalogoSimple("por", cul, porNom, a));
                    String sisNom = Excel.texto(r, h.get("sistema"));
                    UUID sis = cache.computeIfAbsent("sis:" + cul + sisNom, k -> svc.catalogoSimple("sis", cul, sisNom, a));
                    BigDecimal total = Excel.numero(r, h.get("hatotales"));
                    BigDecimal prod = Excel.numero(r, h.get("haproductivas"));
                    UUID lot = svc.lote(fun, sec, lote, total, a);
                    svc.actualizarLote(lot, new CambioLote(null, null, null, null, null, null, sis, Excel.texto(r, h.get("centrocosto"))), a);
                    String ant = Excel.texto(r, h.get("codigosanteriores"));
                    if (!ant.isEmpty()) {
                        svc.agregarCodigosAnteriores(lot, Arrays.asList(ant.split("[,;\\s]+")), a);
                    }
                    BigDecimal anio = Excel.numero(r, h.get("anioproductivo"));
                    BigDecimal plantas = Excel.numero(r, h.get("plantastotales"));
                    svc.loteCampania(lot, cam, new ConfigLote(var, por, prod == null ? total : prod,
                            plantas == null ? 0 : plantas.intValue(), anio == null ? 0 : anio.intValue(),
                            Excel.texto(r, h.get("estadoproductivo"))), a);
                    cuenta.merge("lotes", 1, Integer::sum);
                } catch (NegocioException e) {
                    errores.add(Map.of("hoja", "lotes", "fila", i + 1, "mensaje", e.getMessage()));
                }
            }
            Sheet al = wb.getSheet("alias_variedad");
            if (al != null) {
                Map<String, Integer> ha = Excel.encabezados(al, 0);
                for (int i = 1; i <= al.getLastRowNum(); i++) {
                    Row r = al.getRow(i);
                    String alias = Excel.texto(r, ha.get("alias"));
                    if (alias.isEmpty()) {
                        continue;
                    }
                    try {
                        UUID cul = (UUID) svc.cultivo(Excel.texto(r, ha.get("cultivo"))).get("id");
                        String varNom = Excel.texto(r, ha.get("variedad"));
                        UUID var = svc.variedadPorTexto(cul, varNom)
                                .orElseThrow(() -> NegocioException.invalido("La variedad '" + varNom + "' no existe en el maestro."));
                        svc.alias(var, alias, a);
                        cuenta.merge("alias", 1, Integer::sum);
                    } catch (NegocioException e) {
                        errores.add(Map.of("hoja", "alias_variedad", "fila", i + 1, "mensaje", e.getMessage()));
                    }
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("procesados", cuenta);
        out.put("errores", errores);
        return out;
    }

    @GET
    @Path("plantilla")
    @Produces("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @Operation(summary = "Descarga la plantilla de carga masiva del maestro")
    @RolesAllowed({Roles.CONSULTA, Roles.ADMIN_MAESTRO, Roles.PLANIFICADOR})
    public Response plantilla() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            hoja(wb, "lotes", COLUMNAS, new Object[]{"UVA", "2627", "2026-04-01", "2027-03-31", "CH", "Challapampa", "", "", "CH01", "",
                    "CC-CH-01", 9.2, 9.2, "Parrón", "Sweet Globe", "Salt Creek", 9, "Mature", 14926});
            hoja(wb, "variedades", COLUMNAS_VARIEDAD, new Object[]{"UVA", "SGL", "Sweet Globe", "Verde", "IFG"});
            hoja(wb, "alias_variedad", new String[]{"cultivo", "variedad", "alias"}, new Object[]{"ARA", "Apex (FCM14-057)", "FCM14-057"});
            Sheet ins = wb.createSheet("instrucciones");
            String[] t = {"Una fila por lote y campaña. Re-subir el archivo actualiza los datos existentes.",
                    "cultivo: UVA o ARA (el cultivo es la unidad de negocio). Fechas en formato yyyy-mm-dd.",
                    "fundo_codigo: 2 caracteres (CH, ML, PI...). Vacío = se genera desde el nombre.",
                    "sector_codigo vacío = GENERAL. En arándano el sector es el Equipo (E01, E02...).",
                    "codigos_anteriores: códigos con que el lote aparece en Excel antiguos (ej. L01), separados por coma.",
                    "ha_totales: hectáreas del lote. ha_productivas: hectáreas en producción en la campaña (vacío = ha_totales).",
                    "sistema es del lote; portainjerto, variedad y edad son del lote en la campaña. Vacíos = NO_APLICA.",
                    "variedades: código de 3 caracteres (vacío = se genera), color Roja, Verde, Negra o - y casa genética (se crea si no existe)."};
            for (int i = 0; i < t.length; i++) {
                ins.createRow(i).createCell(0).setCellValue(t[i]);
            }
            wb.write(out);
            return Response.ok(out.toByteArray())
                    .header("Content-Disposition", "attachment; filename=\"plantilla_maestro_agricola.xlsx\"").build();
        }
    }

    private static void hoja(XSSFWorkbook wb, String nombre, String[] columnas, Object[] ejemplo) {
        Sheet s = wb.createSheet(nombre);
        Row h = s.createRow(0);
        Row e = s.createRow(1);
        for (int i = 0; i < columnas.length; i++) {
            h.createCell(i).setCellValue(columnas[i]);
            s.setColumnWidth(i, 18 * 256);
            if (ejemplo[i] instanceof Number n) {
                e.createCell(i).setCellValue(n.doubleValue());
            } else {
                e.createCell(i).setCellValue((String) ejemplo[i]);
            }
        }
    }
}
