/*------------------------------------------------------------------------------
Objeto       : sch_campania.tm_cam_campania
Descripción  : Campañas por cultivo y unidad de negocio.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_campania.tm_cam_campania (
    cam_ui_id_campania          UUID NOT NULL,
    cam_ui_id_cultivo           UUID NOT NULL,
    cam_ui_id_unidad_negocio    UUID NOT NULL,
    cam_v_codigo                VARCHAR(20) NOT NULL,
    cam_v_nombre                VARCHAR(100) NOT NULL,
    cam_d_fecha_inicio          DATE NOT NULL,
    cam_d_fecha_fin             DATE NOT NULL,
    cam_v_estado                VARCHAR(20) NOT NULL DEFAULT 'ABIERTA',
    cam_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cam_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cam_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cam_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cam_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    cam_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    cam_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    cam_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_cam_campania PRIMARY KEY (cam_ui_id_campania),
    CONSTRAINT fk_tm_cam_campania_tm_cul_cultivo FOREIGN KEY (cam_ui_id_cultivo)
        REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo),
    CONSTRAINT fk_tm_cam_campania_tm_une_unidad_negocio FOREIGN KEY (cam_ui_id_unidad_negocio)
        REFERENCES sch_organizacion.tm_une_unidad_negocio (une_ui_id_unidad_negocio),
    CONSTRAINT ck_tm_cam_campania_cam_d_fecha_fin CHECK (cam_d_fecha_fin > cam_d_fecha_inicio),
    CONSTRAINT ck_tm_cam_campania_cam_v_estado CHECK (cam_v_estado IN ('ABIERTA', 'CERRADA'))
);

CREATE UNIQUE INDEX idx_btu_tm_cam_campania_01
    ON sch_campania.tm_cam_campania (cam_ui_id_cultivo, cam_ui_id_unidad_negocio, cam_v_codigo)
    WHERE cam_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_campania.tm_cam_campania IS 'Campañas por cultivo y unidad de negocio.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_ui_id_campania IS 'Identificador de la campaña (UUID v7).';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_ui_id_cultivo IS 'Cultivo de la campaña.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_ui_id_unidad_negocio IS 'Unidad de negocio de la campaña.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_codigo IS 'Código de la campaña (2026-27).';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_nombre IS 'Nombre descriptivo de la campaña.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_d_fecha_inicio IS 'Fecha de inicio de la campaña.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_d_fecha_fin IS 'Fecha de fin de la campaña.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_estado IS 'Estado de la campaña (ABIERTA, CERRADA).';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_campania.tm_cam_campania.cam_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_campania.tm_lca_lote_campania
Descripción  : Configuración de cada lote en una campaña (variedad, área productiva, edad).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_campania.tm_lca_lote_campania (
    lca_ui_id_lote_campania     UUID NOT NULL,
    lca_ui_id_lote              UUID NOT NULL,
    lca_ui_id_campania          UUID NOT NULL,
    lca_ui_id_variedad          UUID NOT NULL,
    lca_ui_id_portainjerto      UUID NOT NULL,
    lca_ui_id_sistema           UUID NOT NULL,
    lca_de_area_productiva_ha   NUMERIC(10,4) NOT NULL,
    lca_i_plantas_totales       INTEGER NOT NULL DEFAULT 0,
    lca_si_anio_productivo      SMALLINT NOT NULL DEFAULT 0,
    lca_v_estado_productivo     VARCHAR(20) NOT NULL DEFAULT '',
    lca_js_atributos            JSONB NOT NULL DEFAULT '{}'::jsonb,
    lca_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lca_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lca_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    lca_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lca_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    lca_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    lca_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    lca_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_lca_lote_campania PRIMARY KEY (lca_ui_id_lote_campania),
    CONSTRAINT fk_tm_lca_lote_campania_tm_lot_lote FOREIGN KEY (lca_ui_id_lote)
        REFERENCES sch_organizacion.tm_lot_lote (lot_ui_id_lote),
    CONSTRAINT fk_tm_lca_lote_campania_tm_cam_campania FOREIGN KEY (lca_ui_id_campania)
        REFERENCES sch_campania.tm_cam_campania (cam_ui_id_campania),
    CONSTRAINT fk_tm_lca_lote_campania_tm_var_variedad FOREIGN KEY (lca_ui_id_variedad)
        REFERENCES sch_catalogo.tm_var_variedad (var_ui_id_variedad),
    CONSTRAINT fk_tm_lca_lote_campania_tm_por_portainjerto FOREIGN KEY (lca_ui_id_portainjerto)
        REFERENCES sch_catalogo.tm_por_portainjerto (por_ui_id_portainjerto),
    CONSTRAINT fk_tm_lca_lote_campania_tm_sis_sistema FOREIGN KEY (lca_ui_id_sistema)
        REFERENCES sch_catalogo.tm_sis_sistema (sis_ui_id_sistema),
    CONSTRAINT ck_tm_lca_lote_campania_lca_de_area_productiva_ha CHECK (lca_de_area_productiva_ha >= 0)
);

CREATE UNIQUE INDEX idx_btu_tm_lca_lote_campania_01
    ON sch_campania.tm_lca_lote_campania (lca_ui_id_lote, lca_ui_id_campania)
    WHERE lca_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tm_lca_lote_campania_01
    ON sch_campania.tm_lca_lote_campania (lca_ui_id_campania);
CREATE INDEX idx_gin_tm_lca_lote_campania_02
    ON sch_campania.tm_lca_lote_campania USING gin (lca_js_atributos);

COMMENT ON TABLE sch_campania.tm_lca_lote_campania IS 'Configuración de cada lote en una campaña (variedad, área productiva, edad).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_lote_campania IS 'Identificador del lote por campaña (UUID v7).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_lote IS 'Lote configurado.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_campania IS 'Campaña de la configuración.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_variedad IS 'Variedad plantada en la campaña.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_portainjerto IS 'Portainjerto (NO_APLICA si el cultivo no usa).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_ui_id_sistema IS 'Sistema de cultivo (NO_APLICA si no se define).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_de_area_productiva_ha IS 'Área productiva en la campaña, en hectáreas.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_i_plantas_totales IS 'Plantas totales del lote.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_si_anio_productivo IS 'Año productivo (0 si no se conoce).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_v_estado_productivo IS 'Estado productivo (1st year, 2nd year, Mature).';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_js_atributos IS 'Atributos propios del cultivo, validados por esquema.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

