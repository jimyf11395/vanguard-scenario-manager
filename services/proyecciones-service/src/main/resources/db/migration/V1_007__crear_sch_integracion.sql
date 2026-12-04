/*------------------------------------------------------------------------------
Objeto       : sch_integracion.tt_out_evento_salida
Descripción  : Outbox de eventos pendientes de publicar en Kafka.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_integracion.tt_out_evento_salida (
    out_ui_id_evento_salida     UUID NOT NULL,
    out_v_topico                VARCHAR(100) NOT NULL,
    out_v_clave                 VARCHAR(100) NOT NULL,
    out_js_payload              JSONB NOT NULL,
    out_bo_flg_enviado          BOOLEAN NOT NULL DEFAULT FALSE,
    out_dt_fecha_envio          TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    out_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    out_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    out_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    out_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    out_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    out_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    out_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    out_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_out_evento_salida PRIMARY KEY (out_ui_id_evento_salida)
);

CREATE INDEX idx_bt_tt_out_evento_salida_01
    ON sch_integracion.tt_out_evento_salida (out_dt_fecha_creacion)
    WHERE out_bo_flg_enviado = FALSE;

COMMENT ON TABLE sch_integracion.tt_out_evento_salida IS 'Outbox de eventos pendientes de publicar en Kafka.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_ui_id_evento_salida IS 'Identificador del evento (UUID v7).';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_topico IS 'Tópico Kafka de destino.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_clave IS 'Clave del mensaje Kafka.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_js_payload IS 'Contenido del evento.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_bo_flg_enviado IS 'Indica si ya se publicó en Kafka.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_dt_fecha_envio IS 'Fecha de publicación en Kafka.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_integracion.tt_out_evento_salida.out_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

