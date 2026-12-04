package pe.vanguard.scn.proyecciones.integracion;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Almacenamiento de archivos fuera de la base de datos (Lineamiento de BD 2.13).
 * El MVP usa un volumen de archivos; el adaptador S3 se agrega cuando Arquitectura defina el producto.
 * La base de datos guarda solo proveedor, ruta, hash, tamaño y tipo en tt_arc_archivo.
 */
@ApplicationScoped
public class Almacenamiento {

    @ConfigProperty(name = "archivos.proveedor")
    String proveedor;

    @ConfigProperty(name = "archivos.ruta-base")
    String rutaBase;

    public String proveedor() {
        return proveedor;
    }

    /** Copia el archivo y devuelve la ruta relativa con la que se ubica después. */
    public String guardar(Path origen, UUID id, String extension) throws IOException {
        LocalDate hoy = LocalDate.now();
        String rel = "%d/%02d/%s.%s".formatted(hoy.getYear(), hoy.getMonthValue(), id, extension);
        Path destino = Path.of(rutaBase).resolve(rel);
        Files.createDirectories(destino.getParent());
        Files.copy(origen, destino);
        return rel;
    }

    public InputStream abrir(String rutaRelativa) throws IOException {
        Path p = Path.of(rutaBase).resolve(rutaRelativa).normalize();
        if (!p.startsWith(Path.of(rutaBase).normalize())) {
            throw new IOException("Ruta fuera del almacenamiento");
        }
        return Files.newInputStream(p);
    }
}
