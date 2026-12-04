package pe.vanguard.scn.proyecciones.comun;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.util.Map;

/** Error de negocio con un mensaje para el usuario. */
public class NegocioException extends RuntimeException {
    private final int status;

    public NegocioException(int status, String mensaje) {
        super(mensaje);
        this.status = status;
    }

    public static NegocioException noEncontrado(String que) {
        return new NegocioException(404, que + " no existe o fue eliminado.");
    }

    public static NegocioException invalido(String mensaje) {
        return new NegocioException(400, mensaje);
    }

    public int status() {
        return status;
    }

    @Provider
    public static class Mapper implements ExceptionMapper<NegocioException> {
        @Override
        public Response toResponse(NegocioException e) {
            return Response.status(e.status()).type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("mensaje", e.getMessage())).build();
        }
    }

    @Provider
    public static class MapperGeneral implements ExceptionMapper<IllegalStateException> {
        private static final Logger LOG = Logger.getLogger(MapperGeneral.class);

        @Override
        public Response toResponse(IllegalStateException e) {
            LOG.error("Error no controlado", e);
            return Response.status(500).type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("mensaje", "Ocurrió un error interno. Revisa los logs con el identificador de traza.")).build();
        }
    }
}
