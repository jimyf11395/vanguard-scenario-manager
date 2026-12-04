/*------------------------------------------------------------------------------
Objeto       : Schema sch_proyeccion
Descripción  : Proyecciones de mano de obra cargadas desde Excel.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE SCHEMA IF NOT EXISTS sch_proyeccion;
COMMENT ON SCHEMA sch_proyeccion IS 'Proyecciones de mano de obra: cabecera versionada y detalle semanal por labor y lote.';

/*------------------------------------------------------------------------------
Objeto       : sch_proyeccion.tt_pmo_proyeccion_mano_obra
Descripción  : Proyecciones de mano de obra por campaña, versionadas por tipo y fecha de corte.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_proyeccion.tt_pmo_proyeccion_mano_obra (
    pmo_ui_id_proyeccion_mano_obra  UUID NOT NULL,
    pmo_ui_id_campania              UUID NOT NULL,
    pmo_v_tipo                      VARCHAR(20) NOT NULL,
    pmo_d_fecha_corte               DATE NOT NULL,
    pmo_i_version                   INTEGER NOT NULL DEFAULT 1,
    pmo_v_nombre                    VARCHAR(100) NOT NULL,
    pmo_v_nombre_origen             VARCHAR(150) NOT NULL DEFAULT '',
    pmo_v_estado                    VARCHAR(20) NOT NULL DEFAULT 'BORRADOR',
    pmo_v_unidad                    VARCHAR(20) NOT NULL DEFAULT 'JORNALES',
    pmo_v_archivo_nombre            VARCHAR(255) NOT NULL DEFAULT '',
    pmo_v_hoja                      VARCHAR(100) NOT NULL DEFAULT '',
    pmo_v_comentario                VARCHAR(500) NOT NULL DEFAULT '',
    pmo_v_usuario_creacion          VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pmo_dt_fecha_creacion           TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pmo_v_usuario_modificacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pmo_dt_fecha_modificacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pmo_v_usuario_eliminacion       VARCHAR(50) NOT NULL DEFAULT '',
    pmo_dt_fecha_eliminacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    pmo_v_ip                        VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    pmo_bo_flg_eliminacion          BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_pmo_proyeccion_mano_obra PRIMARY KEY (pmo_ui_id_proyeccion_mano_obra),
    CONSTRAINT fk_tt_pmo_proyeccion_mano_obra_tm_rcp_campania FOREIGN KEY (pmo_ui_id_campania)
        REFERENCES sch_replica.tm_rcp_campania (rcp_ui_id_campania),
    CONSTRAINT ck_tt_pmo_proyeccion_mano_obra_pmo_v_tipo CHECK (pmo_v_tipo IN ('FORECAST', 'PRESUPUESTO')),
    CONSTRAINT ck_tt_pmo_proyeccion_mano_obra_pmo_v_estado CHECK (pmo_v_estado IN ('BORRADOR', 'PUBLICADO', 'ARCHIVADO')),
    CONSTRAINT ck_tt_pmo_proyeccion_mano_obra_pmo_v_unidad CHECK (pmo_v_unidad IN ('JORNALES', 'PERSONAS'))
);

CREATE UNIQUE INDEX idx_btu_tt_pmo_proyeccion_mano_obra_01
    ON sch_proyeccion.tt_pmo_proyeccion_mano_obra (pmo_ui_id_campania, pmo_v_tipo, pmo_d_fecha_corte, pmo_i_version)
    WHERE pmo_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_proyeccion.tt_pmo_proyeccion_mano_obra IS 'Proyecciones de mano de obra por campaña, versionadas por tipo y fecha de corte.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_ui_id_proyeccion_mano_obra IS 'Identificador de la proyección (UUID v7).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_ui_id_campania IS 'Campaña del maestro agrícola (réplica).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_tipo IS 'Tipo de proyección (FORECAST, PRESUPUESTO).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_d_fecha_corte IS 'Fecha de corte de la proyección.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_i_version IS 'Versión dentro de la campaña, tipo y fecha de corte.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_nombre IS 'Nombre estándar (FC 2026-11 v1).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_nombre_origen IS 'Nombre con que el usuario identifica la proyección en su Excel.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_estado IS 'Estado (BORRADOR, PUBLICADO, ARCHIVADO).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_unidad IS 'Unidad de la cantidad (JORNALES, PERSONAS).';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_archivo_nombre IS 'Nombre del archivo Excel cargado.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_hoja IS 'Hoja del Excel que se importó.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_comentario IS 'Comentario del último cambio de estado.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_proyeccion.tt_pmo_proyeccion_mano_obra.pmo_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_proyeccion.tt_dmo_detalle_mano_obra
Descripción  : Cantidad semanal de mano de obra por labor y lote (o por labor y fundo en packing).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_proyeccion.tt_dmo_detalle_mano_obra (
    dmo_ui_id_detalle_mano_obra     UUID NOT NULL,
    dmo_ui_id_proyeccion_mano_obra  UUID NOT NULL,
    dmo_ui_id_labor                 UUID NOT NULL,
    dmo_ui_id_lote_campania         UUID NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000',
    dmo_v_fundo_codigo              VARCHAR(10) NOT NULL DEFAULT '',
    dmo_d_semana_inicio             DATE NOT NULL,
    dmo_de_cantidad                 NUMERIC(14,4) NOT NULL DEFAULT 0,
    dmo_i_fila_excel                INTEGER NOT NULL DEFAULT 0,
    dmo_v_usuario_creacion          VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    dmo_dt_fecha_creacion           TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dmo_v_usuario_modificacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    dmo_dt_fecha_modificacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dmo_v_usuario_eliminacion       VARCHAR(50) NOT NULL DEFAULT '',
    dmo_dt_fecha_eliminacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    dmo_v_ip                        VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    dmo_bo_flg_eliminacion          BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_dmo_detalle_mano_obra PRIMARY KEY (dmo_ui_id_detalle_mano_obra),
    CONSTRAINT fk_tt_dmo_detalle_mano_obra_tt_pmo_proyeccion_mano_obra FOREIGN KEY (dmo_ui_id_proyeccion_mano_obra)
        REFERENCES sch_proyeccion.tt_pmo_proyeccion_mano_obra (pmo_ui_id_proyeccion_mano_obra),
    CONSTRAINT fk_tt_dmo_detalle_mano_obra_tm_lab_labor FOREIGN KEY (dmo_ui_id_labor)
        REFERENCES sch_catalogo.tm_lab_labor (lab_ui_id_labor),
    CONSTRAINT ck_tt_dmo_detalle_mano_obra_dmo_de_cantidad CHECK (dmo_de_cantidad >= 0)
);

CREATE UNIQUE INDEX idx_btu_tt_dmo_detalle_mano_obra_01
    ON sch_proyeccion.tt_dmo_detalle_mano_obra (dmo_ui_id_proyeccion_mano_obra, dmo_ui_id_labor, dmo_ui_id_lote_campania, dmo_v_fundo_codigo, dmo_d_semana_inicio)
    WHERE dmo_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tt_dmo_detalle_mano_obra_01
    ON sch_proyeccion.tt_dmo_detalle_mano_obra (dmo_ui_id_proyeccion_mano_obra);

COMMENT ON TABLE sch_proyeccion.tt_dmo_detalle_mano_obra IS 'Cantidad semanal de mano de obra por labor y lote (o por labor y fundo en packing).';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_ui_id_detalle_mano_obra IS 'Identificador del detalle (UUID v7).';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_ui_id_proyeccion_mano_obra IS 'Proyección a la que pertenece.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_ui_id_labor IS 'Labor proyectada.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_ui_id_lote_campania IS 'Lote de la campaña; UUID nulo para labores que no se asignan a lote (packing).';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_v_fundo_codigo IS 'Código del fundo (opcional en packing).';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_d_semana_inicio IS 'Lunes de la semana.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_de_cantidad IS 'Jornales o personas de la semana.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_i_fila_excel IS 'Fila del Excel de origen.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_proyeccion.tt_dmo_detalle_mano_obra.dmo_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

