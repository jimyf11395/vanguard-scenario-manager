/*------------------------------------------------------------------------------
Objeto       : sch_replica.tm_rcp_campania
Descripción  : Réplica de campañas del maestro agrícola (vía Kafka).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_replica.tm_rcp_campania (
    rcp_ui_id_campania          UUID NOT NULL,
    rcp_v_codigo                VARCHAR(20) NOT NULL,
    rcp_v_nombre                VARCHAR(100) NOT NULL,
    rcp_v_cultivo_codigo        VARCHAR(20) NOT NULL,
    rcp_v_cultivo_nombre        VARCHAR(100) NOT NULL,
    rcp_v_unidad_negocio        VARCHAR(100) NOT NULL,
    rcp_d_fecha_inicio          DATE NOT NULL,
    rcp_d_fecha_fin             DATE NOT NULL,
    rcp_v_estado                VARCHAR(20) NOT NULL,
    rcp_v_unidad_comercial      VARCHAR(50) NOT NULL,
    rcp_de_kg_unidad_comercial  NUMERIC(10,4) NOT NULL,
    rcp_v_etiqueta_sector       VARCHAR(30) NOT NULL,
    rcp_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rcp_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rcp_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rcp_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rcp_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    rcp_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    rcp_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    rcp_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_rcp_campania PRIMARY KEY (rcp_ui_id_campania)
);


COMMENT ON TABLE sch_replica.tm_rcp_campania IS 'Réplica de campañas del maestro agrícola (vía Kafka).';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_ui_id_campania IS 'Identificador de la campaña en el maestro.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_codigo IS 'Código de la campaña.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_nombre IS 'Nombre de la campaña.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_cultivo_codigo IS 'Código del cultivo.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_cultivo_nombre IS 'Nombre del cultivo.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_unidad_negocio IS 'Nombre de la unidad de negocio.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_d_fecha_inicio IS 'Inicio de la campaña.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_d_fecha_fin IS 'Fin de la campaña.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_estado IS 'Estado de la campaña.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_unidad_comercial IS 'Unidad comercial del cultivo.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_de_kg_unidad_comercial IS 'Kg por unidad comercial.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_etiqueta_sector IS 'Etiqueta del nivel sector en el cultivo.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_replica.tm_rcp_campania.rcp_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_replica.tm_rva_variedad
Descripción  : Réplica de variedades y alias del maestro (vía Kafka).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_replica.tm_rva_variedad (
    rva_ui_id_variedad          UUID NOT NULL,
    rva_v_cultivo_codigo        VARCHAR(20) NOT NULL,
    rva_v_codigo                VARCHAR(30) NOT NULL,
    rva_v_nombre                VARCHAR(100) NOT NULL,
    rva_js_alias                JSONB NOT NULL DEFAULT '[]'::jsonb,
    rva_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rva_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rva_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rva_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rva_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    rva_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    rva_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    rva_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_rva_variedad PRIMARY KEY (rva_ui_id_variedad)
);

CREATE INDEX idx_gin_tm_rva_variedad_01
    ON sch_replica.tm_rva_variedad USING gin (rva_js_alias);

COMMENT ON TABLE sch_replica.tm_rva_variedad IS 'Réplica de variedades y alias del maestro (vía Kafka).';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_ui_id_variedad IS 'Identificador de la variedad en el maestro.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_cultivo_codigo IS 'Código del cultivo.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_codigo IS 'Código de la variedad.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_nombre IS 'Nombre de la variedad.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_js_alias IS 'Alias normalizados de la variedad.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_replica.tm_rva_variedad.rva_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_replica.tm_rlc_lote_campania
Descripción  : Réplica desnormalizada de lotes por campaña (vía Kafka). Sin FK a la réplica de campañas porque los tópicos llegan sin orden garantizado.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_replica.tm_rlc_lote_campania (
    rlc_ui_id_lote_campania     UUID NOT NULL,
    rlc_ui_id_campania          UUID NOT NULL,
    rlc_ui_id_lote              UUID NOT NULL,
    rlc_v_fundo_codigo          VARCHAR(30) NOT NULL,
    rlc_v_fundo_nombre          VARCHAR(100) NOT NULL,
    rlc_v_sector_codigo         VARCHAR(30) NOT NULL,
    rlc_v_sector_nombre         VARCHAR(100) NOT NULL,
    rlc_v_lote_codigo           VARCHAR(30) NOT NULL,
    rlc_de_area_ha              NUMERIC(10,4) NOT NULL,
    rlc_ui_id_variedad          UUID NOT NULL,
    rlc_v_variedad_nombre       VARCHAR(100) NOT NULL,
    rlc_si_anio_productivo      SMALLINT NOT NULL DEFAULT 0,
    rlc_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rlc_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rlc_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    rlc_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rlc_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    rlc_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    rlc_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    rlc_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_rlc_lote_campania PRIMARY KEY (rlc_ui_id_lote_campania)
);

CREATE INDEX idx_bt_tm_rlc_lote_campania_01
    ON sch_replica.tm_rlc_lote_campania (rlc_ui_id_campania, rlc_v_lote_codigo);

COMMENT ON TABLE sch_replica.tm_rlc_lote_campania IS 'Réplica desnormalizada de lotes por campaña (vía Kafka). Sin FK a la réplica de campañas porque los tópicos llegan sin orden garantizado.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_ui_id_lote_campania IS 'Identificador del lote por campaña en el maestro.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_ui_id_campania IS 'Campaña.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_ui_id_lote IS 'Lote.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_fundo_codigo IS 'Código del fundo.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_fundo_nombre IS 'Nombre del fundo.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_sector_codigo IS 'Código del sector.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_sector_nombre IS 'Nombre del sector.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_lote_codigo IS 'Código del lote.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_de_area_ha IS 'Área productiva en hectáreas.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_ui_id_variedad IS 'Variedad del lote en la campaña.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_variedad_nombre IS 'Nombre de la variedad.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_si_anio_productivo IS 'Año productivo.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

