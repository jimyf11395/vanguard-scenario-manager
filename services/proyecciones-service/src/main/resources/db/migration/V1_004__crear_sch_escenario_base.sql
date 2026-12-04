/*------------------------------------------------------------------------------
Objeto       : sch_escenario.tt_esc_escenario
Descripción  : Escenarios de proyección (presupuesto o forecast) por campaña.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.tt_esc_escenario (
    esc_ui_id_escenario         UUID NOT NULL,
    esc_ui_id_campania          UUID NOT NULL,
    esc_v_tipo                  VARCHAR(20) NOT NULL,
    esc_d_fecha_corte           DATE NOT NULL,
    esc_si_version              SMALLINT NOT NULL DEFAULT 1,
    esc_v_nombre                VARCHAR(100) NOT NULL,
    esc_v_nombre_origen         VARCHAR(100) NOT NULL DEFAULT '',
    esc_v_estado                VARCHAR(20) NOT NULL DEFAULT 'BORRADOR',
    esc_v_etapa_base            VARCHAR(20) NOT NULL,
    esc_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    esc_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    esc_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    esc_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    esc_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    esc_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    esc_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    esc_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_esc_escenario PRIMARY KEY (esc_ui_id_escenario),
    CONSTRAINT ck_tt_esc_escenario_esc_v_tipo CHECK (esc_v_tipo IN ('PRESUPUESTO', 'FORECAST')),
    CONSTRAINT ck_tt_esc_escenario_esc_v_estado CHECK (esc_v_estado IN ('BORRADOR', 'VALIDADO', 'PUBLICADO', 'ARCHIVADO'))
);

CREATE UNIQUE INDEX idx_btu_tt_esc_escenario_01
    ON sch_escenario.tt_esc_escenario (esc_ui_id_campania, esc_v_tipo, esc_d_fecha_corte, esc_si_version)
    WHERE esc_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tt_esc_escenario_01
    ON sch_escenario.tt_esc_escenario (esc_ui_id_campania);

COMMENT ON TABLE sch_escenario.tt_esc_escenario IS 'Escenarios de proyección (presupuesto o forecast) por campaña.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_ui_id_escenario IS 'Identificador del escenario (UUID v7).';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_ui_id_campania IS 'Campaña del escenario.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_tipo IS 'Tipo (PRESUPUESTO, FORECAST).';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_d_fecha_corte IS 'Fecha de corte de la proyección.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_si_version IS 'Versión correlativa para el mismo tipo y corte.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_nombre IS 'Nombre estándar generado (ej. FC 2026-10 v1).';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_nombre_origen IS 'Nombre con que se conocía en el Excel (ej. FC OCT, V9.0).';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_estado IS 'Estado (BORRADOR, VALIDADO, PUBLICADO, ARCHIVADO).';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_etapa_base IS 'Etapa en la que se guarda el volumen.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.tt_esc_escenario.esc_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_escenario.ta_ees_escenario_estado
Descripción  : Historial de cambios de estado de los escenarios.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.ta_ees_escenario_estado (
    ees_ui_id_escenario_estado  UUID NOT NULL,
    ees_ui_id_escenario         UUID NOT NULL,
    ees_v_estado_anterior       VARCHAR(20) NOT NULL DEFAULT '',
    ees_v_estado_nuevo          VARCHAR(20) NOT NULL,
    ees_v_comentario            VARCHAR(500) NOT NULL DEFAULT '',
    ees_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ees_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ees_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ees_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ees_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    ees_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    ees_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    ees_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_ta_ees_escenario_estado PRIMARY KEY (ees_ui_id_escenario_estado),
    CONSTRAINT fk_ta_ees_escenario_estado_tt_esc_escenario FOREIGN KEY (ees_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario)
);

CREATE INDEX idx_bt_ta_ees_escenario_estado_01
    ON sch_escenario.ta_ees_escenario_estado (ees_ui_id_escenario);

COMMENT ON TABLE sch_escenario.ta_ees_escenario_estado IS 'Historial de cambios de estado de los escenarios.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_ui_id_escenario_estado IS 'Identificador del cambio (UUID v7).';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_ui_id_escenario IS 'Escenario.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_estado_anterior IS 'Estado anterior.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_estado_nuevo IS 'Estado nuevo.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_comentario IS 'Comentario del cambio.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.ta_ees_escenario_estado.ees_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

