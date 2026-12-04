package pe.vanguard.scn.proyecciones.comun;

import io.quarkus.security.identity.SecurityIdentity;
import io.vertx.core.http.HttpServerRequest;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

/**
 * Usuario funcional e IP de la operación en curso (Lineamiento de BD 2.7.1):
 * el backend informa explícitamente quién originó la operación, no el usuario de conexión.
 */
@RequestScoped
public class Contexto {

    public static final String USUARIO_SISTEMA = "sistema.scn";

    @Inject
    SecurityIdentity identidad;

    @Inject
    HttpServerRequest request;

    public String usuario() {
        if (identidad == null || identidad.isAnonymous()) {
            return USUARIO_SISTEMA;
        }
        String u = identidad.getPrincipal().getName();
        return u.length() > 50 ? u.substring(0, 50) : u;
    }

    public String ip() {
        String xff = request.getHeader("X-Forwarded-For");
        String ip = xff != null && !xff.isBlank() ? xff.split(",")[0].trim()
                : request.remoteAddress() != null ? request.remoteAddress().hostAddress() : "";
        return ip.length() > 40 ? ip.substring(0, 40) : ip;
    }
}
