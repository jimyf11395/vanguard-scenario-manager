/*------------------------------------------------------------------------------
Objeto       : sch_organizacion.tm_une_unidad_negocio
Descripción  : Unidades de negocio o proyectos (GOA, Piscu).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_organizacion.tm_une_unidad_negocio (
    une_ui_id_unidad_negocio    UUID NOT NULL,
    une_v_codigo                VARCHAR(20) NOT NULL,
    une_v_nombre                VARCHAR(100) NOT NULL,
    une_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    une_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    une_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    une_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    une_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    une_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    une_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    une_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_une_unidad_negocio PRIMARY KEY (une_ui_id_unidad_negocio)
);

CREATE UNIQUE INDEX idx_btu_tm_une_unidad_negocio_01
    ON sch_organizacion.tm_une_unidad_negocio (une_v_codigo)
    WHERE une_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_organizacion.tm_une_unidad_negocio IS 'Unidades de negocio o proyectos (GOA, Piscu).';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_ui_id_unidad_negocio IS 'Identificador de la unidad de negocio (UUID v7).';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_codigo IS 'Código de la unidad de negocio.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_nombre IS 'Nombre de la unidad de negocio.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_organizacion.tm_une_unidad_negocio.une_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_organizacion.tm_fun_fundo
Descripción  : Fundos agrícolas.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_organizacion.tm_fun_fundo (
    fun_ui_id_fundo             UUID NOT NULL,
    fun_ui_id_unidad_negocio    UUID NOT NULL,
    fun_v_codigo                VARCHAR(30) NOT NULL,
    fun_v_nombre                VARCHAR(100) NOT NULL,
    fun_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fun_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fun_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    fun_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fun_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    fun_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    fun_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    fun_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_fun_fundo PRIMARY KEY (fun_ui_id_fundo),
    CONSTRAINT fk_tm_fun_fundo_tm_une_unidad_negocio FOREIGN KEY (fun_ui_id_unidad_negocio)
        REFERENCES sch_organizacion.tm_une_unidad_negocio (une_ui_id_unidad_negocio)
);

CREATE UNIQUE INDEX idx_btu_tm_fun_fundo_01
    ON sch_organizacion.tm_fun_fundo (fun_ui_id_unidad_negocio, fun_v_codigo)
    WHERE fun_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_organizacion.tm_fun_fundo IS 'Fundos agrícolas.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_ui_id_fundo IS 'Identificador del fundo (UUID v7).';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_ui_id_unidad_negocio IS 'Unidad de negocio dueña del fundo.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_codigo IS 'Código del fundo.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_nombre IS 'Nombre del fundo.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_organizacion.tm_sec_sector
Descripción  : Agrupación de lotes dentro de un fundo (equipo, módulo). GENERAL por defecto.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_organizacion.tm_sec_sector (
    sec_ui_id_sector            UUID NOT NULL,
    sec_ui_id_fundo             UUID NOT NULL,
    sec_v_codigo                VARCHAR(30) NOT NULL,
    sec_v_nombre                VARCHAR(100) NOT NULL,
    sec_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sec_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sec_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sec_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sec_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    sec_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    sec_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    sec_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_sec_sector PRIMARY KEY (sec_ui_id_sector),
    CONSTRAINT fk_tm_sec_sector_tm_fun_fundo FOREIGN KEY (sec_ui_id_fundo)
        REFERENCES sch_organizacion.tm_fun_fundo (fun_ui_id_fundo)
);

CREATE UNIQUE INDEX idx_btu_tm_sec_sector_01
    ON sch_organizacion.tm_sec_sector (sec_ui_id_fundo, sec_v_codigo)
    WHERE sec_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_organizacion.tm_sec_sector IS 'Agrupación de lotes dentro de un fundo (equipo, módulo). GENERAL por defecto.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_ui_id_sector IS 'Identificador del sector (UUID v7).';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_ui_id_fundo IS 'Fundo al que pertenece el sector.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_codigo IS 'Código del sector (E01, GENERAL).';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_nombre IS 'Nombre del sector.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_organizacion.tm_sec_sector.sec_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_organizacion.tm_lot_lote
Descripción  : Maestro de lotes agrícolas.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_organizacion.tm_lot_lote (
    lot_ui_id_lote              UUID NOT NULL,
    lot_ui_id_fundo             UUID NOT NULL,
    lot_ui_id_sector            UUID NOT NULL,
    lot_v_codigo                VARCHAR(30) NOT NULL,
    lot_de_area_ha              NUMERIC(10,4) NOT NULL,
    lot_d_fecha_plantacion      DATE NOT NULL DEFAULT DATE '1900-01-01',
    lot_bo_flg_activo           BOOLEAN NOT NULL DEFAULT TRUE,
    lot_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lot_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lot_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lot_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lot_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    lot_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    lot_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    lot_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_lot_lote PRIMARY KEY (lot_ui_id_lote),
    CONSTRAINT fk_tm_lot_lote_tm_fun_fundo FOREIGN KEY (lot_ui_id_fundo)
        REFERENCES sch_organizacion.tm_fun_fundo (fun_ui_id_fundo),
    CONSTRAINT fk_tm_lot_lote_tm_sec_sector FOREIGN KEY (lot_ui_id_sector)
        REFERENCES sch_organizacion.tm_sec_sector (sec_ui_id_sector),
    CONSTRAINT ck_tm_lot_lote_lot_de_area_ha CHECK (lot_de_area_ha > 0)
);

CREATE UNIQUE INDEX idx_btu_tm_lot_lote_01
    ON sch_organizacion.tm_lot_lote (lot_ui_id_fundo, lot_v_codigo)
    WHERE lot_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tm_lot_lote_01
    ON sch_organizacion.tm_lot_lote (lot_ui_id_sector);

COMMENT ON TABLE sch_organizacion.tm_lot_lote IS 'Maestro de lotes agrícolas.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_ui_id_lote IS 'Identificador del lote (UUID v7).';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_ui_id_fundo IS 'Fundo al que pertenece el lote.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_ui_id_sector IS 'Sector al que pertenece el lote.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_codigo IS 'Código del lote (CH01, L01).';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_de_area_ha IS 'Área total del lote en hectáreas.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_d_fecha_plantacion IS 'Fecha de plantación (1900-01-01 si no se conoce).';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_bo_flg_activo IS 'Indica si el lote está activo.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

