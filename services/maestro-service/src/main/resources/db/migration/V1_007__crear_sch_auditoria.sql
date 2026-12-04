/*------------------------------------------------------------------------------
Objeto       : Schema sch_auditoria
Descripción  : Trazabilidad de cambios del maestro agrícola.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE SCHEMA IF NOT EXISTS sch_auditoria;
COMMENT ON SCHEMA sch_auditoria IS 'Bitácora de cambios del maestro agrícola.';

/*------------------------------------------------------------------------------
Objeto       : sch_auditoria.ta_bit_bitacora
Descripción  : Bitácora de cambios del maestro: qué cambió, valor anterior y nuevo, quién, cuándo y desde dónde.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_auditoria.ta_bit_bitacora (
    bit_ui_id_bitacora          UUID NOT NULL,
    bit_v_entidad               VARCHAR(30) NOT NULL,
    bit_ui_id_registro          UUID NOT NULL,
    bit_v_operacion             VARCHAR(20) NOT NULL,
    bit_v_origen                VARCHAR(20) NOT NULL,
    bit_v_descripcion           VARCHAR(250) NOT NULL,
    bit_js_antes                JSONB NOT NULL DEFAULT '{}'::jsonb,
    bit_js_despues              JSONB NOT NULL DEFAULT '{}'::jsonb,
    bit_js_campos               JSONB NOT NULL DEFAULT '[]'::jsonb,
    bit_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    bit_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    bit_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    bit_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    bit_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    bit_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    bit_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    bit_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_ta_bit_bitacora PRIMARY KEY (bit_ui_id_bitacora),
    CONSTRAINT ck_ta_bit_bitacora_bit_v_operacion CHECK (bit_v_operacion IN ('CREAR', 'MODIFICAR', 'ELIMINAR'))
);

CREATE INDEX idx_bt_ta_bit_bitacora_01
    ON sch_auditoria.ta_bit_bitacora (bit_v_entidad, bit_ui_id_registro);
CREATE INDEX idx_bt_ta_bit_bitacora_02
    ON sch_auditoria.ta_bit_bitacora (bit_dt_fecha_creacion);
CREATE INDEX idx_bt_ta_bit_bitacora_03
    ON sch_auditoria.ta_bit_bitacora (bit_v_usuario_creacion);

COMMENT ON TABLE sch_auditoria.ta_bit_bitacora IS 'Bitácora de cambios del maestro: qué cambió, valor anterior y nuevo, quién, cuándo y desde dónde.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_ui_id_bitacora IS 'Identificador del registro de bitácora (UUID v7).';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_entidad IS 'Entidad modificada (LOTE, LOTE_CAMPANIA, FUNDO, VARIEDAD...).';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_ui_id_registro IS 'Identificador del registro modificado.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_operacion IS 'Operación (CREAR, MODIFICAR, ELIMINAR).';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_origen IS 'Origen del cambio (API, CARGA_MASIVA).';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_descripcion IS 'Descripción legible del registro (ej. Lote CH01 · Challapampa).';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_js_antes IS 'Valores antes del cambio.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_js_despues IS 'Valores después del cambio.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_js_campos IS 'Campos que cambiaron.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_auditoria.ta_bit_bitacora.bit_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

