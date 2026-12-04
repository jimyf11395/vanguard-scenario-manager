/*------------------------------------------------------------------------------
Objeto       : sch_regla.tm_fco_factor_conversion
Descripción  : Factores para pasar de una etapa de volumen a otra (kg campo, proceso, exportable).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_regla.tm_fco_factor_conversion (
    fco_ui_id_factor_conversion  UUID NOT NULL,
    fco_v_cultivo_codigo         VARCHAR(20) NOT NULL,
    fco_v_etapa_origen           VARCHAR(20) NOT NULL,
    fco_v_etapa_destino          VARCHAR(20) NOT NULL,
    fco_de_factor                NUMERIC(12,6) NOT NULL,
    fco_v_descripcion            VARCHAR(250) NOT NULL DEFAULT '',
    fco_v_usuario_creacion       VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fco_dt_fecha_creacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fco_v_usuario_modificacion   VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fco_dt_fecha_modificacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fco_v_usuario_eliminacion    VARCHAR(50) NOT NULL DEFAULT '',
    fco_dt_fecha_eliminacion     TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    fco_v_ip                     VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    fco_bo_flg_eliminacion       BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_fco_factor_conversion PRIMARY KEY (fco_ui_id_factor_conversion),
    CONSTRAINT ck_tm_fco_factor_conversion_fco_de_factor CHECK (fco_de_factor > 0)
);

CREATE UNIQUE INDEX idx_btu_tm_fco_factor_conversion_01
    ON sch_regla.tm_fco_factor_conversion (fco_v_cultivo_codigo, fco_v_etapa_origen, fco_v_etapa_destino)
    WHERE fco_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_regla.tm_fco_factor_conversion IS 'Factores para pasar de una etapa de volumen a otra (kg campo, proceso, exportable).';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_ui_id_factor_conversion IS 'Identificador del factor (UUID v7).';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_cultivo_codigo IS 'Código del cultivo.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_etapa_origen IS 'Etapa de origen (KG_CAMPO, KG_PROCESO, KG_EXPORTABLE).';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_etapa_destino IS 'Etapa de destino.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_de_factor IS 'Multiplicador origen a destino.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_descripcion IS 'Origen del factor.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_regla.tm_fco_factor_conversion.fco_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

