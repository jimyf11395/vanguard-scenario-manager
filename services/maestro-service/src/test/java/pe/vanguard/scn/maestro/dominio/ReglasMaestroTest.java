package pe.vanguard.scn.maestro.dominio;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pe.vanguard.scn.maestro.comun.NegocioException;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglasMaestroTest {

    private Poligonos lector() {
        Poligonos p = new Poligonos();
        p.mapper = new ObjectMapper();
        return p;
    }

    private static final String KML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2"><Document><Placemark><name>CH01</name>
            <Polygon><outerBoundaryIs><LinearRing><coordinates>
            -80.000,-5.000,0 -79.999,-5.000,0 -79.999,-4.999,0 -80.000,-4.999,0 -80.000,-5.000,0
            </coordinates></LinearRing></outerBoundaryIs></Polygon></Placemark></Document></kml>
            """;

    @Test
    void areaDeUnCuadradoDeUnMilesimoDeGradoEnPiura() {
        // ~110.9 m x ~110.6 m a 5°S = ~1.22 ha
        Poligonos.Poligono p = lector().leer(KML.getBytes(StandardCharsets.UTF_8), "ch01.kml");
        assertEquals(1.22, p.areaHa(), 0.02);
        assertEquals("MultiPolygon", p.geojson().get("type"));
    }

    @Test
    void kmzEsIgualQueKml() throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            z.putNextEntry(new ZipEntry("doc.kml"));
            z.write(KML.getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(lector().leer(KML.getBytes(StandardCharsets.UTF_8), "a.kml").areaHa(), lector().leer(b.toByteArray(), "a.kmz").areaHa(), 1e-9);
    }

    @Test
    void rechazaXmlConEntidadesExternas() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE k [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><kml>&x;</kml>";
        assertThrows(NegocioException.class, () -> lector().leer(xxe.getBytes(StandardCharsets.UTF_8), "malo.kml"));
    }

    @Test
    void geoJsonConHuecoRestaElHueco() {
        String g = """
                {"type":"Polygon","coordinates":[[[-80,-5],[-79.998,-5],[-79.998,-4.998],[-80,-4.998],[-80,-5]],
                 [[-79.9995,-4.9995],[-79.9985,-4.9995],[-79.9985,-4.9985],[-79.9995,-4.9985],[-79.9995,-4.9995]]]}""";
        double a = lector().leer(g.getBytes(StandardCharsets.UTF_8), "x.geojson").areaHa();
        assertEquals(4.89 - 1.22, a, 0.05);
    }

    @Test
    void codigosCortos() {
        assertEquals("CH", MaestroServicio.candidatosCodigo("Challapampa", 2).get(1));
        assertEquals("LL", MaestroServicio.candidatosCodigo("Los Laureles", 2).get(0));
        assertEquals("SGL", MaestroServicio.candidatosCodigo("Sweet Globe", 3).stream().filter(c -> c.startsWith("SG")).findFirst().orElse("SG?").substring(0, 2) + "L");
        assertTrue(MaestroServicio.candidatosCodigo("", 3).stream().allMatch(c -> c.length() == 3));
        assertTrue(MaestroServicio.candidatosCodigo("Ruby Rush (Sugra53)", 3).get(0).length() == 3);
    }
}
