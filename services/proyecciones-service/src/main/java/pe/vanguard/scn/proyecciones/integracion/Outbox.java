package pe.vanguard.scn.proyecciones.integracion;

import io.quarkus.scheduler.Scheduled;
import io.smallrye.reactive.messaging.kafka.api.OutgoingKafkaRecordMetadata;
import io.smallrye.reactive.messaging.MutinyEmitter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.jboss.logging.Logger;
import pe.vanguard.scn.proyecciones.comun.Db;
import pe.vanguard.scn.proyecciones.comun.UuidV7;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Patrón outbox: el evento se guarda en sch_integracion.tt_out_evento_salida dentro de la misma
 * transacción del cambio de negocio; un proceso periódico lo publica en Kafka y lo marca como enviado.
 */
@ApplicationScoped
public class Outbox {
    private static final Logger LOG = Logger.getLogger(Outbox.class);

    @Inject
    Db db;

    @Inject
    @Channel("eventos-salida")
    MutinyEmitter<String> emisor;

    public void encolar(String topico, String clave, Object payload, String usuario, String ip) {
        db.ejecutar("""
                INSERT INTO sch_integracion.tt_out_evento_salida
                    (out_ui_id_evento_salida, out_v_topico, out_v_clave, out_js_payload,
                     out_v_usuario_creacion, out_v_usuario_modificacion, out_v_ip)
                VALUES (?, ?, ?, CAST(? AS jsonb), ?, ?, ?)
                """, UuidV7.nuevo(), topico, clave, db.json(payload), usuario, usuario, ip);
    }

    @Scheduled(every = "2s", delayed = "15s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void publicarPendientes() {
        List<Map<String, Object>> pendientes = db.filas("""
                SELECT out_ui_id_evento_salida AS id, out_v_topico AS topico, out_v_clave AS clave,
                       out_js_payload::text AS payload
                FROM sch_integracion.tt_out_evento_salida
                WHERE out_bo_flg_enviado = FALSE AND out_bo_flg_eliminacion = FALSE
                ORDER BY out_dt_fecha_creacion
                LIMIT 200
                FOR UPDATE SKIP LOCKED
                """);
        for (Map<String, Object> ev : pendientes) {
            try {
                Message<String> m = Message.of((String) ev.get("payload")).addMetadata(
                        OutgoingKafkaRecordMetadata.<String>builder()
                                .withTopic((String) ev.get("topico"))
                                .withKey((String) ev.get("clave")).build());
                emisor.sendMessage(m).await().atMost(Duration.ofSeconds(10));
                db.ejecutar("""
                        UPDATE sch_integracion.tt_out_evento_salida
                        SET out_bo_flg_enviado = TRUE, out_dt_fecha_envio = CURRENT_TIMESTAMP,
                            out_v_usuario_modificacion = 'sistema.scn', out_dt_fecha_modificacion = CURRENT_TIMESTAMP
                        WHERE out_ui_id_evento_salida = ?
                        """, (UUID) ev.get("id"));
            } catch (Exception e) {
                LOG.warnf("No se pudo publicar el evento %s en %s; se reintentará: %s", ev.get("id"), ev.get("topico"), e.getMessage());
                return;
            }
        }
    }
}
