/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_are_area_labor
Descripción  : Áreas donde se ejecutan las labores (Campo, Packing).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_are_area_labor (
    are_ui_id_area_labor        UUID NOT NULL,
    are_v_codigo                VARCHAR(10) NOT NULL,
    are_v_nombre                VARCHAR(100) NOT NULL,
    are_bo_flg_usa_lote         BOOLEAN NOT NULL DEFAULT TRUE,
    are_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    are_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    are_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    are_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    are_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    are_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    are_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    are_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_are_area_labor PRIMARY KEY (are_ui_id_area_labor)
);

CREATE UNIQUE INDEX idx_btu_tm_are_area_labor_01
    ON sch_catalogo.tm_are_area_labor (are_v_codigo)
    WHERE are_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_are_area_labor IS 'Áreas donde se ejecutan las labores (Campo, Packing).';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_ui_id_area_labor IS 'Identificador del área (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_codigo IS 'Código corto del área (CAM, PAC).';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_nombre IS 'Nombre del área.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_bo_flg_usa_lote IS 'Indica si las labores del área se asignan a un lote (Campo sí, Packing no).';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_are_area_labor.are_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_lab_labor
Descripción  : Labores de campo y packing que se proyectan en mano de obra.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_lab_labor (
    lab_ui_id_labor             UUID NOT NULL,
    lab_ui_id_area_labor        UUID NOT NULL,
    lab_v_codigo                VARCHAR(10) NOT NULL,
    lab_v_nombre                VARCHAR(100) NOT NULL,
    lab_v_unidad_rendimiento    VARCHAR(30) NOT NULL DEFAULT '',
    lab_v_descripcion           VARCHAR(250) NOT NULL DEFAULT '',
    lab_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lab_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lab_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lab_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lab_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    lab_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    lab_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    lab_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_lab_labor PRIMARY KEY (lab_ui_id_labor),
    CONSTRAINT fk_tm_lab_labor_tm_are_area_labor FOREIGN KEY (lab_ui_id_area_labor)
        REFERENCES sch_catalogo.tm_are_area_labor (are_ui_id_area_labor)
);

CREATE UNIQUE INDEX idx_btu_tm_lab_labor_01
    ON sch_catalogo.tm_lab_labor (lab_v_codigo)
    WHERE lab_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tm_lab_labor_01
    ON sch_catalogo.tm_lab_labor (lab_ui_id_area_labor);

COMMENT ON TABLE sch_catalogo.tm_lab_labor IS 'Labores de campo y packing que se proyectan en mano de obra.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_ui_id_labor IS 'Identificador de la labor (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_ui_id_area_labor IS 'Área de la labor.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_codigo IS 'Código corto de la labor (POD, COS, EMB...).';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_nombre IS 'Nombre de la labor.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_unidad_rendimiento IS 'Unidad en que se mide el avance de la labor (plantas, kg, cajas...).';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_descripcion IS 'Descripción de la labor.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_lab_labor.lab_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

