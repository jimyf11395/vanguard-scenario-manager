/*------------------------------------------------------------------------------
Objeto       : sch_escenario.tt_efe_evento_fenologico
Descripción  : Eventos fenológicos proyectados por lote (poda, cianamida, cosecha).
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.tt_efe_evento_fenologico (
    efe_ui_id_evento_fenologico  UUID NOT NULL,
    efe_ui_id_escenario          UUID NOT NULL,
    efe_ui_id_lote_campania      UUID NOT NULL,
    efe_v_tipo                   VARCHAR(20) NOT NULL,
    efe_d_fecha                  DATE NOT NULL,
    efe_v_origen                 VARCHAR(20) NOT NULL,
    efe_v_usuario_creacion       VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    efe_dt_fecha_creacion        TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    efe_v_usuario_modificacion   VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    efe_dt_fecha_modificacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    efe_v_usuario_eliminacion    VARCHAR(50) NOT NULL DEFAULT '',
    efe_dt_fecha_eliminacion     TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    efe_v_ip                     VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    efe_bo_flg_eliminacion       BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_efe_evento_fenologico PRIMARY KEY (efe_ui_id_evento_fenologico),
    CONSTRAINT fk_tt_efe_evento_fenologico_tt_esc_escenario FOREIGN KEY (efe_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT fk_tt_efe_evento_fenologico_tm_rlc_lote_campania FOREIGN KEY (efe_ui_id_lote_campania)
        REFERENCES sch_replica.tm_rlc_lote_campania (rlc_ui_id_lote_campania)
);

CREATE UNIQUE INDEX idx_btu_tt_efe_evento_fenologico_01
    ON sch_escenario.tt_efe_evento_fenologico (efe_ui_id_escenario, efe_ui_id_lote_campania, efe_v_tipo)
    WHERE efe_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_escenario.tt_efe_evento_fenologico IS 'Eventos fenológicos proyectados por lote (poda, cianamida, cosecha).';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_ui_id_evento_fenologico IS 'Identificador del evento (UUID v7).';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_ui_id_escenario IS 'Escenario.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_ui_id_lote_campania IS 'Lote por campaña.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_tipo IS 'Tipo (PODA, CIANAMIDA, INICIO_COSECHA, FIN_COSECHA).';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_d_fecha IS 'Fecha del evento.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_origen IS 'Origen (IMPORTADO, CALCULADO).';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.tt_efe_evento_fenologico.efe_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_escenario.tt_pse_proyeccion_semanal
Descripción  : Volumen proyectado por lote y semana, en kg de la etapa base del escenario.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.tt_pse_proyeccion_semanal (
    pse_ui_id_proyeccion_semanal  UUID NOT NULL,
    pse_ui_id_escenario           UUID NOT NULL,
    pse_ui_id_lote_campania       UUID NOT NULL,
    pse_d_semana_inicio           DATE NOT NULL,
    pse_v_etapa                   VARCHAR(20) NOT NULL,
    pse_de_cantidad_original      NUMERIC(14,4) NOT NULL,
    pse_de_cantidad               NUMERIC(14,4) NOT NULL,
    pse_v_usuario_creacion        VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pse_dt_fecha_creacion         TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pse_v_usuario_modificacion    VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    pse_dt_fecha_modificacion     TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pse_v_usuario_eliminacion     VARCHAR(50) NOT NULL DEFAULT '',
    pse_dt_fecha_eliminacion      TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    pse_v_ip                      VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    pse_bo_flg_eliminacion        BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_pse_proyeccion_semanal PRIMARY KEY (pse_ui_id_proyeccion_semanal),
    CONSTRAINT fk_tt_pse_proyeccion_semanal_tt_esc_escenario FOREIGN KEY (pse_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT fk_tt_pse_proyeccion_semanal_tm_rlc_lote_campania FOREIGN KEY (pse_ui_id_lote_campania)
        REFERENCES sch_replica.tm_rlc_lote_campania (rlc_ui_id_lote_campania),
    CONSTRAINT ck_tt_pse_proyeccion_semanal_pse_d_semana_inicio CHECK (EXTRACT(ISODOW FROM pse_d_semana_inicio) = 1),
    CONSTRAINT ck_tt_pse_proyeccion_semanal_pse_de_cantidad CHECK (pse_de_cantidad >= 0)
);

CREATE UNIQUE INDEX idx_btu_tt_pse_proyeccion_semanal_01
    ON sch_escenario.tt_pse_proyeccion_semanal (pse_ui_id_escenario, pse_ui_id_lote_campania, pse_d_semana_inicio, pse_v_etapa)
    WHERE pse_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_escenario.tt_pse_proyeccion_semanal IS 'Volumen proyectado por lote y semana, en kg de la etapa base del escenario.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_ui_id_proyeccion_semanal IS 'Identificador (UUID v7).';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_ui_id_escenario IS 'Escenario.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_ui_id_lote_campania IS 'Lote por campaña.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_d_semana_inicio IS 'Lunes de la semana.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_v_etapa IS 'Etapa del volumen (KG_CAMPO, KG_PROCESO, KG_EXPORTABLE).';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_de_cantidad_original IS 'Kg importados del Excel.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_de_cantidad IS 'Kg después de aplicar los ajustes del simulador.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.tt_pse_proyeccion_semanal.pse_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

/*------------------------------------------------------------------------------
Objeto       : sch_escenario.tt_aju_ajuste_curva
Descripción  : Ajustes del simulador, en orden. Reaplicarlos sobre la cantidad original reproduce la curva.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_escenario.tt_aju_ajuste_curva (
    aju_ui_id_ajuste_curva      UUID NOT NULL,
    aju_ui_id_escenario         UUID NOT NULL,
    aju_i_orden                 INTEGER NOT NULL,
    aju_v_tipo                  VARCHAR(20) NOT NULL,
    aju_js_filtro               JSONB NOT NULL DEFAULT '{}'::jsonb,
    aju_d_semana_inicio         DATE NOT NULL DEFAULT DATE '1900-01-01',
    aju_de_valor                NUMERIC(16,4) NOT NULL DEFAULT 0,
    aju_v_comentario            VARCHAR(500) NOT NULL DEFAULT '',
    aju_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    aju_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    aju_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    aju_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    aju_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    aju_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    aju_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    aju_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tt_aju_ajuste_curva PRIMARY KEY (aju_ui_id_ajuste_curva),
    CONSTRAINT fk_tt_aju_ajuste_curva_tt_esc_escenario FOREIGN KEY (aju_ui_id_escenario)
        REFERENCES sch_escenario.tt_esc_escenario (esc_ui_id_escenario),
    CONSTRAINT ck_tt_aju_ajuste_curva_aju_v_tipo CHECK (aju_v_tipo IN ('DESPLAZAMIENTO', 'ESCALA', 'PUNTO', 'RESTABLECER'))
);

CREATE UNIQUE INDEX idx_btu_tt_aju_ajuste_curva_01
    ON sch_escenario.tt_aju_ajuste_curva (aju_ui_id_escenario, aju_i_orden)
    WHERE aju_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_escenario.tt_aju_ajuste_curva IS 'Ajustes del simulador, en orden. Reaplicarlos sobre la cantidad original reproduce la curva.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_ui_id_ajuste_curva IS 'Identificador del ajuste (UUID v7).';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_ui_id_escenario IS 'Escenario ajustado.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_i_orden IS 'Orden de aplicación.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_tipo IS 'Tipo (DESPLAZAMIENTO, ESCALA, PUNTO, RESTABLECER).';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_js_filtro IS 'Filtro al que aplica (fundo, sector, variedad).';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_d_semana_inicio IS 'Semana ajustada (solo PUNTO).';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_de_valor IS 'Días, factor o kg objetivo según el tipo.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_comentario IS 'Motivo del ajuste.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_escenario.tt_aju_ajuste_curva.aju_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';

