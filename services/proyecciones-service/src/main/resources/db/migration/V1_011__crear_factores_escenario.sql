/*------------------------------------------------------------------------------
Objeto       : sch_escenario.tt_fes_factor_escenario
Descripción  : Factores externos que ajustan la curva del escenario después de los ajustes manuales.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.tt_fes_factor_escenario (
    fes_ui_id_factor_escenario  UUID NOT NULL,
    fes_ui_id_escenario         UUID NOT NULL,
    fes_i_orden                 INTEGER NOT NULL,
    fes_v_tipo                  VARCHAR(20) NOT NULL,
    fes_v_subtipo               VARCHAR(30) NOT NULL DEFAULT '',
    fes_v_intensidad            VARCHAR(20) NOT NULL DEFAULT '',
    fes_v_nombre                VARCHAR(150) NOT NULL,
    fes_v_descripcion           VARCHAR(1000) NOT NULL DEFAULT '',
    fes_js_alcance              JSONB NOT NULL DEFAULT '{}'::jsonb,
    fes_d_fecha_desde           DATE NOT NULL DEFAULT DATE '1900-01-01',
    fes_d_fecha_hasta           DATE NOT NULL DEFAULT DATE '1900-01-01',
    fes_de_probabilidad         NUMERIC(5,2) NOT NULL DEFAULT 100,
    fes_js_parametros           JSONB NOT NULL DEFAULT '{}'::jsonb,
    fes_v_origen                VARCHAR(10) NOT NULL DEFAULT 'MANUAL',
    fes_ui_id_sugerencia_ia     UUID NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000',
    fes_v_fuente                VARCHAR(300) NOT NULL DEFAULT '',
    fes_bo_flg_activo           BOOLEAN NOT NULL DEFAULT TRUE,
    fes_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fes_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fes_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fes_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fes_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    fes_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    fes_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    fes_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_fes_factor_escenario PRIMARY KEY (fes_ui_id_factor_escenario),
    CONSTRAINT fk_tt_fes_factor_escenario_tt_esc_escenario FOREIGN KEY (fes_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT ck_tt_fes_factor_escenario_fes_v_tipo CHECK (fes_v_tipo IN ('CLIMA', 'ENOS', 'HUELGA', 'PODA', 'SANIDAD', 'MANO_OBRA', 'LOGISTICA', 'HIDRICO', 'OTRO')),
    CONSTRAINT ck_tt_fes_factor_escenario_fes_v_origen CHECK (fes_v_origen IN ('MANUAL', 'IA')),
    CONSTRAINT ck_tt_fes_factor_escenario_fes_de_probabilidad CHECK (fes_de_probabilidad BETWEEN 0 AND 100)
);

CREATE UNIQUE INDEX idx_btu_tt_fes_factor_escenario_01
    ON sch_escenario.tt_fes_factor_escenario (fes_ui_id_escenario, fes_i_orden)
    WHERE fes_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_escenario.tt_fes_factor_escenario IS 'Factores externos que ajustan la curva del escenario después de los ajustes manuales.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_ui_id_factor_escenario IS 'Identificador del factor (UUID v7).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_ui_id_escenario IS 'Escenario al que aplica.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_i_orden IS 'Orden de aplicación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_tipo IS 'Tipo (CLIMA, ENOS, HUELGA, PODA, SANIDAD, MANO_OBRA, LOGISTICA, HIDRICO, OTRO).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_subtipo IS 'Subtipo dentro del tipo (OLA_CALOR, NINO_COSTERO, PARO_AGRARIO...).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_intensidad IS 'Intensidad de referencia usada para los valores de partida.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_nombre IS 'Nombre corto del factor.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_descripcion IS 'Descripción o justificación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_js_alcance IS 'Lotes a los que aplica (fundo, sector, variedad, anio).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_d_fecha_desde IS 'Inicio de la ventana del efecto (1900-01-01 = toda la campaña).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_d_fecha_hasta IS 'Fin de la ventana del efecto (1900-01-01 = toda la campaña).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_de_probabilidad IS 'Probabilidad de ocurrencia en %; el efecto se pondera por ella.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_js_parametros IS 'Efecto: volumenPct, dias, capacidadPct, recuperaPct, semanasRecuperacion y días por lote.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_origen IS 'Origen (MANUAL, IA).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_ui_id_sugerencia_ia IS 'Sugerencia de IA de la que salió (UUID nulo si es manual).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_fuente IS 'Fuente de la información (comunicado ENFEN, SENAMHI, noticia...).';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_bo_flg_activo IS 'Si el factor se aplica a la curva.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.tt_fes_factor_escenario.fes_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_escenario.ta_sia_sugerencia_ia
Descripción  : Consultas al asistente de IA sobre un escenario y lo que respondió (trazabilidad).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.ta_sia_sugerencia_ia (
    sia_ui_id_sugerencia_ia     UUID NOT NULL,
    sia_ui_id_escenario         UUID NOT NULL,
    sia_v_consulta              VARCHAR(4000) NOT NULL DEFAULT '',
    sia_bo_flg_busqueda_web     BOOLEAN NOT NULL DEFAULT FALSE,
    sia_v_modelo                VARCHAR(50) NOT NULL,
    sia_js_respuesta            JSONB NOT NULL DEFAULT '{}'::jsonb,
    sia_i_tokens_entrada        INTEGER NOT NULL DEFAULT 0,
    sia_i_tokens_salida         INTEGER NOT NULL DEFAULT 0,
    sia_v_estado                VARCHAR(15) NOT NULL,
    sia_v_error                 VARCHAR(1000) NOT NULL DEFAULT '',
    sia_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sia_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sia_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sia_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sia_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    sia_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    sia_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    sia_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_ta_sia_sugerencia_ia PRIMARY KEY (sia_ui_id_sugerencia_ia),
    CONSTRAINT fk_ta_sia_sugerencia_ia_tt_esc_escenario FOREIGN KEY (sia_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT ck_ta_sia_sugerencia_ia_sia_v_estado CHECK (sia_v_estado IN ('OK', 'ERROR', 'RECHAZADA'))
);

CREATE INDEX idx_bt_ta_sia_sugerencia_ia_01
    ON sch_escenario.ta_sia_sugerencia_ia (sia_ui_id_escenario, sia_dt_fecha_creacion);

COMMENT ON TABLE sch_escenario.ta_sia_sugerencia_ia IS 'Consultas al asistente de IA sobre un escenario y lo que respondió (trazabilidad).';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_ui_id_sugerencia_ia IS 'Identificador de la consulta (UUID v7).';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_ui_id_escenario IS 'Escenario consultado.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_consulta IS 'Lo que escribió el usuario.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_bo_flg_busqueda_web IS 'Si se permitió buscar información actual en la web.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_modelo IS 'Modelo de IA usado.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_js_respuesta IS 'Propuesta devuelta por la IA.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_i_tokens_entrada IS 'Tokens de entrada consumidos.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_i_tokens_salida IS 'Tokens de salida consumidos.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_estado IS 'Resultado (OK, ERROR, RECHAZADA).';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_error IS 'Detalle del error, si lo hubo.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

