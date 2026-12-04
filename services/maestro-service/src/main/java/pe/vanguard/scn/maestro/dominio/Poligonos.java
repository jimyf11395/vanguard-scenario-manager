package pe.vanguard.scn.maestro.dominio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import pe.vanguard.scn.maestro.comun.NegocioException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Lee el polígono de un lote o fundo desde KMZ, KML o GeoJSON y lo normaliza a GeoJSON MultiPolygon (WGS84).
 * Calcula el área geodésica en hectáreas. El XML se lee sin DTD ni entidades externas (XXE) y con límites de tamaño.
 */
@ApplicationScoped
public class Poligonos {
    private static final long MAX_KML_BYTES = 20L * 1024 * 1024;
    private static final int MAX_PUNTOS = 200_000;
    private static final double RADIO_TIERRA_M = 6_378_137.0;

    @Inject
    ObjectMapper mapper;

    public record Poligono(Map<String, Object> geojson, double areaHa, int puntos) {
    }

    public Poligono leer(byte[] datos, String nombreArchivo) {
        String n = nombreArchivo == null ? "" : nombreArchivo.toLowerCase(Locale.ROOT);
        List<List<List<double[]>>> poligonos;
        try {
            if (n.endsWith(".kmz")) {
                poligonos = desdeKml(kmlDeKmz(datos));
            } else if (n.endsWith(".kml")) {
                poligonos = desdeKml(datos);
            } else if (n.endsWith(".geojson") || n.endsWith(".json")) {
                poligonos = desdeGeoJson(mapper.readTree(datos));
            } else {
                throw NegocioException.invalido("Sube un archivo .kmz, .kml o .geojson.");
            }
        } catch (NegocioException e) {
            throw e;
        } catch (Exception e) {
            throw NegocioException.invalido("No se pudo leer el polígono: " + e.getMessage());
        }
        if (poligonos.isEmpty()) {
            throw NegocioException.invalido("El archivo no contiene polígonos (Polygon o MultiPolygon).");
        }
        int puntos = 0;
        double area = 0;
        List<Object> coords = new ArrayList<>();
        for (List<List<double[]>> p : poligonos) {
            List<Object> anillos = new ArrayList<>();
            for (int i = 0; i < p.size(); i++) {
                List<double[]> anillo = p.get(i);
                puntos += anillo.size();
                double a = Math.abs(areaAnillo(anillo));
                area += i == 0 ? a : -a;
                List<Object> pts = new ArrayList<>();
                for (double[] c : anillo) {
                    pts.add(List.of(redondear(c[0]), redondear(c[1])));
                }
                anillos.add(pts);
            }
            coords.add(anillos);
        }
        if (puntos > MAX_PUNTOS) {
            throw NegocioException.invalido("El polígono tiene demasiados puntos (" + puntos + "). Simplifícalo antes de subirlo.");
        }
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("type", "MultiPolygon");
        g.put("coordinates", coords);
        return new Poligono(g, Math.max(0, area) / 10_000.0, puntos);
    }

    private static double redondear(double v) {
        return Math.round(v * 1e7) / 1e7;
    }

    private byte[] kmlDeKmz(byte[] kmz) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(kmz))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (!e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(".kml")) {
                    return leerLimitado(zip);
                }
            }
        }
        throw NegocioException.invalido("El KMZ no contiene un archivo .kml.");
    }

    private static byte[] leerLimitado(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int r;
        while ((r = in.read(buf)) > 0) {
            total += r;
            if (total > MAX_KML_BYTES) {
                throw NegocioException.invalido("El KML dentro del KMZ es demasiado grande.");
            }
            out.write(buf, 0, r);
        }
        return out.toByteArray();
    }

    private List<List<List<double[]>>> desdeKml(byte[] kml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setXIncludeAware(false);
        f.setExpandEntityReferences(false);
        DocumentBuilder b = f.newDocumentBuilder();
        Document doc = b.parse(new ByteArrayInputStream(kml));
        NodeList polys = doc.getElementsByTagNameNS("*", "Polygon");
        List<List<List<double[]>>> out = new ArrayList<>();
        for (int i = 0; i < polys.getLength(); i++) {
            Element p = (Element) polys.item(i);
            List<List<double[]>> anillos = new ArrayList<>();
            anillos.addAll(anillosKml(p, "outerBoundaryIs"));
            if (anillos.isEmpty()) {
                continue;
            }
            anillos.addAll(anillosKml(p, "innerBoundaryIs"));
            out.add(anillos);
        }
        return out;
    }

    private static List<List<double[]>> anillosKml(Element poligono, String borde) {
        List<List<double[]>> out = new ArrayList<>();
        NodeList bordes = poligono.getElementsByTagNameNS("*", borde);
        for (int i = 0; i < bordes.getLength(); i++) {
            NodeList cs = ((Element) bordes.item(i)).getElementsByTagNameNS("*", "coordinates");
            for (int j = 0; j < cs.getLength(); j++) {
                List<double[]> anillo = new ArrayList<>();
                for (String t : cs.item(j).getTextContent().trim().split("\\s+")) {
                    if (t.isBlank()) {
                        continue;
                    }
                    String[] p = t.split(",");
                    anillo.add(punto(Double.parseDouble(p[0]), Double.parseDouble(p[1])));
                }
                if (anillo.size() >= 3) {
                    out.add(anillo);
                }
            }
        }
        return out;
    }

    private static List<List<List<double[]>>> desdeGeoJson(JsonNode n) {
        List<List<List<double[]>>> out = new ArrayList<>();
        String tipo = n.path("type").asText();
        switch (tipo) {
            case "FeatureCollection" -> n.path("features").forEach(f -> out.addAll(desdeGeoJson(f)));
            case "Feature" -> out.addAll(desdeGeoJson(n.path("geometry")));
            case "Polygon" -> out.add(anillosGeoJson(n.path("coordinates")));
            case "MultiPolygon" -> n.path("coordinates").forEach(p -> out.add(anillosGeoJson(p)));
            default -> {
                // otras geometrías (puntos, líneas) se ignoran
            }
        }
        return out;
    }

    private static List<List<double[]>> anillosGeoJson(JsonNode poligono) {
        List<List<double[]>> anillos = new ArrayList<>();
        poligono.forEach(r -> {
            List<double[]> anillo = new ArrayList<>();
            r.forEach(c -> anillo.add(punto(c.get(0).asDouble(), c.get(1).asDouble())));
            if (anillo.size() >= 3) {
                anillos.add(anillo);
            }
        });
        return anillos;
    }

    private static double[] punto(double lon, double lat) {
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90) {
            throw NegocioException.invalido("Coordenada fuera de rango (" + lon + ", " + lat + "). Usa WGS84 (longitud, latitud).");
        }
        return new double[]{lon, lat};
    }

    /** Área de un anillo en m² sobre la esfera (Chamberlain y Duquette, 2007). */
    static double areaAnillo(List<double[]> anillo) {
        double total = 0;
        int n = anillo.size();
        for (int i = 0; i < n; i++) {
            double[] p1 = anillo.get(i);
            double[] p2 = anillo.get((i + 1) % n);
            total += Math.toRadians(p2[0] - p1[0]) * (2 + Math.sin(Math.toRadians(p1[1])) + Math.sin(Math.toRadians(p2[1])));
        }
        return total * RADIO_TIERRA_M * RADIO_TIERRA_M / 2.0;
    }
}
