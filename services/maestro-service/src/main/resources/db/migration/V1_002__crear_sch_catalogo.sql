/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_cul_cultivo
Descripción  : Cultivos gestionados (uva, arándano).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_cul_cultivo (
    cul_ui_id_cultivo           UUID NOT NULL,
    cul_v_codigo                VARCHAR(20) NOT NULL,
    cul_v_nombre                VARCHAR(100) NOT NULL,
    cul_v_unidad_comercial      VARCHAR(50) NOT NULL,
    cul_de_kg_unidad_comercial  NUMERIC(10,4) NOT NULL DEFAULT 1,
    cul_v_etiqueta_sector       VARCHAR(30) NOT NULL DEFAULT 'Sector',
    cul_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cul_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cul_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cul_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cul_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    cul_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    cul_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    cul_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_cul_cultivo PRIMARY KEY (cul_ui_id_cultivo),
    CONSTRAINT ck_tm_cul_cultivo_cul_de_kg_unidad_comercial CHECK (cul_de_kg_unidad_comercial > 0)
);

CREATE UNIQUE INDEX idx_btu_tm_cul_cultivo_01
    ON sch_catalogo.tm_cul_cultivo (cul_v_codigo)
    WHERE cul_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_cul_cultivo IS 'Cultivos gestionados (uva, arándano).';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_ui_id_cultivo IS 'Identificador del cultivo (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_codigo IS 'Código del cultivo (UVA, ARANDANO).';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_nombre IS 'Nombre del cultivo.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_unidad_comercial IS 'Unidad comercial de venta (ej. Caja 8.2 kg).';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_de_kg_unidad_comercial IS 'Kg por unidad comercial.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_etiqueta_sector IS 'Cómo se llama el nivel sector en este cultivo (Equipo, Sector).';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_var_variedad
Descripción  : Variedades por cultivo.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_var_variedad (
    var_ui_id_variedad          UUID NOT NULL,
    var_ui_id_cultivo           UUID NOT NULL,
    var_v_codigo                VARCHAR(30) NOT NULL,
    var_v_nombre                VARCHAR(100) NOT NULL,
    var_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    var_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    var_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    var_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    var_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    var_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    var_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    var_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_var_variedad PRIMARY KEY (var_ui_id_variedad),
    CONSTRAINT fk_tm_var_variedad_tm_cul_cultivo FOREIGN KEY (var_ui_id_cultivo)
        REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo)
);

CREATE UNIQUE INDEX idx_btu_tm_var_variedad_01
    ON sch_catalogo.tm_var_variedad (var_ui_id_cultivo, var_v_codigo)
    WHERE var_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_var_variedad IS 'Variedades por cultivo.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_ui_id_variedad IS 'Identificador de la variedad (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_ui_id_cultivo IS 'Cultivo al que pertenece la variedad.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_codigo IS 'Código de la variedad.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_nombre IS 'Nombre comercial de la variedad.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_ali_alias
Descripción  : Textos alternativos con que una entidad aparece en los Excel.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_ali_alias (
    ali_ui_id_alias             UUID NOT NULL,
    ali_v_entidad               VARCHAR(30) NOT NULL,
    ali_ui_id_entidad           UUID NOT NULL,
    ali_v_valor_origen          VARCHAR(150) NOT NULL,
    ali_v_valor_normalizado     VARCHAR(150) NOT NULL,
    ali_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ali_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ali_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ali_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ali_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    ali_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    ali_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    ali_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_ali_alias PRIMARY KEY (ali_ui_id_alias)
);

CREATE UNIQUE INDEX idx_btu_tm_ali_alias_01
    ON sch_catalogo.tm_ali_alias (ali_v_entidad, ali_v_valor_normalizado)
    WHERE ali_bo_flg_eliminacion = FALSE;
CREATE INDEX idx_bt_tm_ali_alias_01
    ON sch_catalogo.tm_ali_alias (ali_ui_id_entidad);

COMMENT ON TABLE sch_catalogo.tm_ali_alias IS 'Textos alternativos con que una entidad aparece en los Excel.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_ui_id_alias IS 'Identificador del alias (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_entidad IS 'Tipo de entidad (VARIEDAD).';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_ui_id_entidad IS 'Identificador de la entidad referida.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_valor_origen IS 'Texto tal como aparece en el origen.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_valor_normalizado IS 'Texto en minúsculas sin espacios ni signos, usado para resolver.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_ali_alias.ali_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_por_portainjerto
Descripción  : Portainjertos por cultivo.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_por_portainjerto (
    por_ui_id_portainjerto      UUID NOT NULL,
    por_ui_id_cultivo           UUID NOT NULL,
    por_v_codigo                VARCHAR(30) NOT NULL,
    por_v_nombre                VARCHAR(100) NOT NULL,
    por_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    por_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    por_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    por_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    por_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    por_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    por_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    por_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_por_portainjerto PRIMARY KEY (por_ui_id_portainjerto),
    CONSTRAINT fk_tm_por_portainjerto_tm_cul_cultivo FOREIGN KEY (por_ui_id_cultivo)
        REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo)
);

CREATE UNIQUE INDEX idx_btu_tm_por_portainjerto_01
    ON sch_catalogo.tm_por_portainjerto (por_ui_id_cultivo, por_v_codigo)
    WHERE por_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_por_portainjerto IS 'Portainjertos por cultivo.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_ui_id_portainjerto IS 'Identificador (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_ui_id_cultivo IS 'Cultivo al que pertenece.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_codigo IS 'Código.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_nombre IS 'Nombre.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_por_portainjerto.por_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_sis_sistema
Descripción  : Sistemas de cultivo o conducción por cultivo.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_sis_sistema (
    sis_ui_id_sistema           UUID NOT NULL,
    sis_ui_id_cultivo           UUID NOT NULL,
    sis_v_codigo                VARCHAR(30) NOT NULL,
    sis_v_nombre                VARCHAR(100) NOT NULL,
    sis_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sis_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sis_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    sis_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sis_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    sis_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    sis_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    sis_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_sis_sistema PRIMARY KEY (sis_ui_id_sistema),
    CONSTRAINT fk_tm_sis_sistema_tm_cul_cultivo FOREIGN KEY (sis_ui_id_cultivo)
        REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo)
);

CREATE UNIQUE INDEX idx_btu_tm_sis_sistema_01
    ON sch_catalogo.tm_sis_sistema (sis_ui_id_cultivo, sis_v_codigo)
    WHERE sis_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_sis_sistema IS 'Sistemas de cultivo o conducción por cultivo.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_ui_id_sistema IS 'Identificador (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_ui_id_cultivo IS 'Cultivo al que pertenece.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_codigo IS 'Código.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_nombre IS 'Nombre.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_sis_sistema.sis_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

