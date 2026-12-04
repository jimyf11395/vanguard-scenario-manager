/*------------------------------------------------------------------------------
Objeto       : sch_importacion.tm_pla_plantilla_importacion
Descripción  : Formatos de Excel aceptados por la importación.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_importacion.tm_pla_plantilla_importacion (
    pla_ui_id_plantilla_importacion  UUID NOT NULL,
    pla_v_codigo                     VARCHAR(30) NOT NULL,
    pla_v_nombre                     VARCHAR(100) NOT NULL,
    pla_v_cultivo_codigo             VARCHAR(20) NOT NULL,
    pla_v_etapa_captura              VARCHAR(20) NOT NULL,
    pla_v_unidad_captura             VARCHAR(20) NOT NULL,
    pla_v_hoja_sugerida              VARCHAR(50) NOT NULL DEFAULT '',
    pla_v_descripcion                VARCHAR(500) NOT NULL DEFAULT '',
    pla_v_usuario_creacion           VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pla_dt_fecha_creacion            TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pla_v_usuario_modificacion       VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pla_dt_fecha_modificacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pla_v_usuario_eliminacion        VARCHAR(50) NOT NULL DEFAULT '',
    pla_dt_fecha_eliminacion         TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    pla_v_ip                         VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    pla_bo_flg_eliminacion           BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_pla_plantilla_importacion PRIMARY KEY (pla_ui_id_plantilla_importacion)
);

CREATE UNIQUE INDEX idx_btu_tm_pla_plantilla_importacion_01
    ON sch_importacion.tm_pla_plantilla_importacion (pla_v_codigo)
    WHERE pla_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_importacion.tm_pla_plantilla_importacion IS 'Formatos de Excel aceptados por la importación.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_ui_id_plantilla_importacion IS 'Identificador de la plantilla (UUID v7).';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_codigo IS 'Código de la plantilla.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_nombre IS 'Nombre de la plantilla.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_cultivo_codigo IS 'Cultivo al que aplica (TODOS si es estándar).';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_etapa_captura IS 'Etapa que trae el Excel.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_unidad_captura IS 'Unidad que trae el Excel (KG, UNIDAD_COMERCIAL).';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_hoja_sugerida IS 'Hoja que se propone por defecto.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_descripcion IS 'Descripción del formato.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_importacion.tm_pla_plantilla_importacion.pla_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_importacion.tt_arc_archivo
Descripción  : Metadatos de archivos subidos. El contenido vive en almacenamiento de archivos, no en la base de datos.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_importacion.tt_arc_archivo (
    arc_ui_id_archivo           UUID NOT NULL,
    arc_v_nombre_original       VARCHAR(255) NOT NULL,
    arc_v_proveedor             VARCHAR(30) NOT NULL,
    arc_v_ruta_almacenamiento   VARCHAR(500) NOT NULL,
    arc_c_hash_sha256           CHAR(64) NOT NULL,
    arc_bi_tamanio_bytes        BIGINT NOT NULL,
    arc_v_tipo_mime             VARCHAR(100) NOT NULL DEFAULT '',
    arc_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    arc_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    arc_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    arc_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    arc_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    arc_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    arc_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    arc_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_arc_archivo PRIMARY KEY (arc_ui_id_archivo)
);

CREATE INDEX idx_bt_tt_arc_archivo_01
    ON sch_importacion.tt_arc_archivo (arc_c_hash_sha256);

COMMENT ON TABLE sch_importacion.tt_arc_archivo IS 'Metadatos de archivos subidos. El contenido vive en almacenamiento de archivos, no en la base de datos.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_ui_id_archivo IS 'Identificador del archivo (UUID v7).';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_nombre_original IS 'Nombre del archivo subido.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_proveedor IS 'Proveedor de almacenamiento (FILESYSTEM, S3).';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_ruta_almacenamiento IS 'Ruta o clave del archivo en el almacenamiento.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_c_hash_sha256 IS 'Hash SHA-256 del contenido.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_bi_tamanio_bytes IS 'Tamaño en bytes.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_tipo_mime IS 'Tipo MIME declarado.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_importacion.tt_arc_archivo.arc_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_importacion.tt_imp_importacion
Descripción  : Importaciones de Excel de proyección.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_importacion.tt_imp_importacion (
    imp_ui_id_importacion            UUID NOT NULL,
    imp_ui_id_escenario              UUID NOT NULL,
    imp_ui_id_plantilla_importacion  UUID NOT NULL,
    imp_ui_id_archivo                UUID NOT NULL,
    imp_v_hoja                       VARCHAR(100) NOT NULL,
    imp_v_estado                     VARCHAR(20) NOT NULL DEFAULT 'VALIDADA',
    imp_i_filas_total                INTEGER NOT NULL DEFAULT 0,
    imp_i_filas_ok                   INTEGER NOT NULL DEFAULT 0,
    imp_i_filas_advertencia          INTEGER NOT NULL DEFAULT 0,
    imp_i_filas_error                INTEGER NOT NULL DEFAULT 0,
    imp_i_lotes_sin_proyeccion       INTEGER NOT NULL DEFAULT 0,
    imp_v_usuario_creacion           VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    imp_dt_fecha_creacion            TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    imp_v_usuario_modificacion       VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    imp_dt_fecha_modificacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    imp_v_usuario_eliminacion        VARCHAR(50) NOT NULL DEFAULT '',
    imp_dt_fecha_eliminacion         TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    imp_v_ip                         VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    imp_bo_flg_eliminacion           BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_imp_importacion PRIMARY KEY (imp_ui_id_importacion),
    CONSTRAINT fk_tt_imp_importacion_tt_esc_escenario FOREIGN KEY (imp_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT fk_tt_imp_importacion_tm_pla_plantilla_importacion FOREIGN KEY (imp_ui_id_plantilla_importacion)
        REFERENCES sch_importacion.tm_pla_plantilla_importacion (pla_ui_id_plantilla_importacion),
    CONSTRAINT fk_tt_imp_importacion_tt_arc_archivo FOREIGN KEY (imp_ui_id_archivo)
        REFERENCES sch_importacion.tt_arc_archivo (arc_ui_id_archivo),
    CONSTRAINT ck_tt_imp_importacion_imp_v_estado CHECK (imp_v_estado IN ('VALIDADA', 'CONFIRMADA', 'DESCARTADA'))
);

CREATE INDEX idx_bt_tt_imp_importacion_01
    ON sch_importacion.tt_imp_importacion (imp_ui_id_escenario);

COMMENT ON TABLE sch_importacion.tt_imp_importacion IS 'Importaciones de Excel de proyección.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_ui_id_importacion IS 'Identificador de la importación (UUID v7).';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_ui_id_escenario IS 'Escenario que alimenta.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_ui_id_plantilla_importacion IS 'Plantilla usada para leer el Excel.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_ui_id_archivo IS 'Archivo de origen.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_hoja IS 'Hoja leída.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_estado IS 'Estado (VALIDADA, CONFIRMADA, DESCARTADA).';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_i_filas_total IS 'Filas leídas.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_i_filas_ok IS 'Filas sin observaciones.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_i_filas_advertencia IS 'Filas con advertencias.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_i_filas_error IS 'Filas con error (no se cargan).';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_i_lotes_sin_proyeccion IS 'Lotes del maestro sin fila en el Excel.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_importacion.tt_imp_importacion.imp_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_importacion.tx_ifi_importacion_fila
Descripción  : Staging: filas leídas del Excel con su resultado de validación.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_importacion.tx_ifi_importacion_fila (
    ifi_ui_id_importacion_fila  UUID NOT NULL,
    ifi_ui_id_importacion       UUID NOT NULL,
    ifi_i_fila_excel            INTEGER NOT NULL,
    ifi_v_fundo                 VARCHAR(100) NOT NULL DEFAULT '',
    ifi_v_sector                VARCHAR(100) NOT NULL DEFAULT '',
    ifi_v_lote                  VARCHAR(50) NOT NULL DEFAULT '',
    ifi_v_variedad              VARCHAR(150) NOT NULL DEFAULT '',
    ifi_ui_id_lote_campania     UUID NULL,
    ifi_v_severidad             VARCHAR(20) NOT NULL,
    ifi_js_mensajes             JSONB NOT NULL DEFAULT '[]'::jsonb,
    ifi_js_datos                JSONB NOT NULL DEFAULT '{}'::jsonb,
    ifi_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ifi_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ifi_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    ifi_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ifi_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    ifi_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    ifi_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    ifi_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tx_ifi_importacion_fila PRIMARY KEY (ifi_ui_id_importacion_fila),
    CONSTRAINT fk_tx_ifi_importacion_fila_tt_imp_importacion FOREIGN KEY (ifi_ui_id_importacion)
        REFERENCES sch_importacion.tt_imp_importacion (imp_ui_id_importacion),
    CONSTRAINT ck_tx_ifi_importacion_fila_ifi_v_severidad CHECK (ifi_v_severidad IN ('OK', 'ADVERTENCIA', 'ERROR'))
);

CREATE INDEX idx_bt_tx_ifi_importacion_fila_01
    ON sch_importacion.tx_ifi_importacion_fila (ifi_ui_id_importacion);

COMMENT ON TABLE sch_importacion.tx_ifi_importacion_fila IS 'Staging: filas leídas del Excel con su resultado de validación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_ui_id_importacion_fila IS 'Identificador de la fila (UUID v7).';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_ui_id_importacion IS 'Importación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_i_fila_excel IS 'Número de fila en el Excel.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_fundo IS 'Fundo tal como viene en el Excel.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_sector IS 'Sector tal como viene en el Excel.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_lote IS 'Lote tal como viene en el Excel.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_variedad IS 'Variedad tal como viene en el Excel.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_ui_id_lote_campania IS 'Lote resuelto en el maestro. NULL cuando no se pudo resolver (fila con error).';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_severidad IS 'Resultado (OK, ADVERTENCIA, ERROR).';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_js_mensajes IS 'Mensajes de validación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_js_datos IS 'Eventos y volumen semanal normalizados.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_importacion.tx_ifi_importacion_fila.ifi_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

