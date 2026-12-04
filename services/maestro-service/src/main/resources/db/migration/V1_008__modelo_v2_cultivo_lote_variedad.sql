/*------------------------------------------------------------------------------
Objeto       : Modelo v2 del maestro
Descripción  : Unifica cultivo y unidad de negocio, mueve el sistema al lote, agrega centro de costo, polígonos, casa genética y color.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_cge_casa_genetica
Descripción  : Casas genéticas (obtentores) de las variedades.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE TABLE sch_catalogo.tm_cge_casa_genetica (
    cge_ui_id_casa_genetica     UUID NOT NULL,
    cge_v_codigo                VARCHAR(10) NOT NULL,
    cge_v_nombre                VARCHAR(100) NOT NULL,
    cge_v_usuario_creacion      VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cge_dt_fecha_creacion       TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cge_v_usuario_modificacion  VARCHAR(50) NOT NULL DEFAULT SESSION_USER,
    cge_dt_fecha_modificacion   TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cge_v_usuario_eliminacion   VARCHAR(50) NOT NULL DEFAULT '',
    cge_dt_fecha_eliminacion    TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00',
    cge_v_ip                    VARCHAR(40) NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), ''),
    cge_bo_flg_eliminacion      BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_tm_cge_casa_genetica PRIMARY KEY (cge_ui_id_casa_genetica)
);

CREATE UNIQUE INDEX idx_btu_tm_cge_casa_genetica_01
    ON sch_catalogo.tm_cge_casa_genetica (cge_v_codigo)
    WHERE cge_bo_flg_eliminacion = FALSE;

COMMENT ON TABLE sch_catalogo.tm_cge_casa_genetica IS 'Casas genéticas (obtentores) de las variedades.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_ui_id_casa_genetica IS 'Identificador de la casa genética (UUID v7).';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_codigo IS 'Código corto de la casa genética.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_nombre IS 'Nombre de la casa genética.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_usuario_creacion IS 'Usuario que creó el registro.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_dt_fecha_creacion IS 'Fecha y hora de creación.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_usuario_modificacion IS 'Usuario de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_dt_fecha_modificacion IS 'Fecha y hora de la última modificación.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_usuario_eliminacion IS 'Usuario que realizó la eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_dt_fecha_eliminacion IS 'Fecha de eliminación lógica.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_v_ip IS 'IP desde la que se realizó la última operación.';
COMMENT ON COLUMN sch_catalogo.tm_cge_casa_genetica.cge_bo_flg_eliminacion IS 'Indicador de eliminación lógica.';


INSERT INTO sch_catalogo.tm_cge_casa_genetica (cge_ui_id_casa_genetica, cge_v_codigo, cge_v_nombre, cge_v_usuario_creacion, cge_v_usuario_modificacion)
VALUES ('019ac0a0-0000-7000-8000-000000000031', 'ND', 'No definida', 'scn.mvp', 'scn.mvp');

-- 1. Cultivo = unidad de negocio: el fundo pertenece al cultivo -------------------------------------
ALTER TABLE sch_organizacion.tm_fun_fundo ADD COLUMN fun_ui_id_cultivo UUID;
UPDATE sch_organizacion.tm_fun_fundo f
   SET fun_ui_id_cultivo = (SELECT c.cam_ui_id_cultivo FROM sch_campania.tm_cam_campania c
                             WHERE c.cam_ui_id_unidad_negocio = f.fun_ui_id_unidad_negocio
                             ORDER BY c.cam_bo_flg_eliminacion, c.cam_dt_fecha_creacion LIMIT 1);
UPDATE sch_organizacion.tm_fun_fundo
   SET fun_ui_id_cultivo = (SELECT cul_ui_id_cultivo FROM sch_catalogo.tm_cul_cultivo WHERE cul_v_codigo = 'UVA')
 WHERE fun_ui_id_cultivo IS NULL;
ALTER TABLE sch_organizacion.tm_fun_fundo ALTER COLUMN fun_ui_id_cultivo SET NOT NULL;
ALTER TABLE sch_organizacion.tm_fun_fundo ADD CONSTRAINT fk_tm_fun_fundo_tm_cul_cultivo
    FOREIGN KEY (fun_ui_id_cultivo) REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo);
DROP INDEX sch_organizacion.idx_btu_tm_fun_fundo_01;
ALTER TABLE sch_organizacion.tm_fun_fundo DROP CONSTRAINT fk_tm_fun_fundo_tm_une_unidad_negocio;
ALTER TABLE sch_organizacion.tm_fun_fundo DROP COLUMN fun_ui_id_unidad_negocio;
CREATE UNIQUE INDEX idx_btu_tm_fun_fundo_01 ON sch_organizacion.tm_fun_fundo (fun_ui_id_cultivo, fun_v_codigo)
    WHERE fun_bo_flg_eliminacion = FALSE;
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_ui_id_cultivo IS 'Cultivo (unidad de negocio) al que pertenece el fundo.';

DROP INDEX sch_campania.idx_btu_tm_cam_campania_01;
ALTER TABLE sch_campania.tm_cam_campania DROP CONSTRAINT fk_tm_cam_campania_tm_une_unidad_negocio;
ALTER TABLE sch_campania.tm_cam_campania DROP COLUMN cam_ui_id_unidad_negocio;
CREATE UNIQUE INDEX idx_btu_tm_cam_campania_01 ON sch_campania.tm_cam_campania (cam_ui_id_cultivo, cam_v_codigo)
    WHERE cam_bo_flg_eliminacion = FALSE;

DROP TABLE sch_organizacion.tm_une_unidad_negocio;

-- 2. Sistema de cultivo a nivel de lote ------------------------------------------------------------
ALTER TABLE sch_organizacion.tm_lot_lote ADD COLUMN lot_ui_id_sistema UUID;
UPDATE sch_organizacion.tm_lot_lote l
   SET lot_ui_id_sistema = (SELECT lca.lca_ui_id_sistema FROM sch_campania.tm_lca_lote_campania lca
                             WHERE lca.lca_ui_id_lote = l.lot_ui_id_lote
                             ORDER BY lca.lca_bo_flg_eliminacion, lca.lca_dt_fecha_modificacion DESC LIMIT 1);
UPDATE sch_organizacion.tm_lot_lote l
   SET lot_ui_id_sistema = (SELECT s.sis_ui_id_sistema FROM sch_catalogo.tm_sis_sistema s
                              JOIN sch_organizacion.tm_fun_fundo f ON f.fun_ui_id_cultivo = s.sis_ui_id_cultivo
                             WHERE f.fun_ui_id_fundo = l.lot_ui_id_fundo AND s.sis_v_codigo = 'NO_APLICA' LIMIT 1)
 WHERE lot_ui_id_sistema IS NULL;
ALTER TABLE sch_organizacion.tm_lot_lote ALTER COLUMN lot_ui_id_sistema SET NOT NULL;
ALTER TABLE sch_organizacion.tm_lot_lote ADD CONSTRAINT fk_tm_lot_lote_tm_sis_sistema
    FOREIGN KEY (lot_ui_id_sistema) REFERENCES sch_catalogo.tm_sis_sistema (sis_ui_id_sistema);
ALTER TABLE sch_campania.tm_lca_lote_campania DROP CONSTRAINT fk_tm_lca_lote_campania_tm_sis_sistema;
ALTER TABLE sch_campania.tm_lca_lote_campania DROP COLUMN lca_ui_id_sistema;
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_ui_id_sistema IS 'Sistema de cultivo o conducción del lote (NO_APLICA si no se define).';

-- 3. Lote: centro de costo, polígono y códigos anteriores ------------------------------------------
ALTER TABLE sch_organizacion.tm_lot_lote
    ADD COLUMN lot_v_centro_costo VARCHAR(30) NOT NULL DEFAULT '',
    ADD COLUMN lot_js_poligono JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN lot_de_area_poligono_ha NUMERIC(12,4) NOT NULL DEFAULT 0,
    ADD COLUMN lot_v_poligono_archivo VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN lot_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_centro_costo IS 'Centro de costo contable del lote.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_js_poligono IS 'Polígono del lote en GeoJSON (WGS84), obtenido del KMZ/KML/GeoJSON subido.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_de_area_poligono_ha IS 'Área geodésica del polígono en hectáreas.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_poligono_archivo IS 'Nombre del archivo del que se tomó el polígono.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_js_codigos_anteriores IS 'Códigos que tuvo el lote; la importación de Excel los reconoce.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_de_area_ha IS 'Hectáreas totales del lote.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_de_area_productiva_ha IS 'Hectáreas productivas del lote en la campaña.';

-- 4. Fundo: polígono ---------------------------------------------------------------------------------
ALTER TABLE sch_organizacion.tm_fun_fundo
    ADD COLUMN fun_js_poligono JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN fun_de_area_poligono_ha NUMERIC(12,4) NOT NULL DEFAULT 0,
    ADD COLUMN fun_v_poligono_archivo VARCHAR(255) NOT NULL DEFAULT '';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_js_poligono IS 'Polígono del fundo en GeoJSON (WGS84).';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_de_area_poligono_ha IS 'Área geodésica del polígono en hectáreas.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_poligono_archivo IS 'Nombre del archivo del que se tomó el polígono.';

-- 5. Variedad: color y casa genética -------------------------------------------------------------------
ALTER TABLE sch_catalogo.tm_var_variedad
    ADD COLUMN var_v_color VARCHAR(7) NOT NULL DEFAULT '',
    ADD COLUMN var_ui_id_casa_genetica UUID NOT NULL DEFAULT '019ac0a0-0000-7000-8000-000000000031';
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT fk_tm_var_variedad_tm_cge_casa_genetica
    FOREIGN KEY (var_ui_id_casa_genetica) REFERENCES sch_catalogo.tm_cge_casa_genetica (cge_ui_id_casa_genetica);
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT ck_tm_var_variedad_var_v_color
    CHECK (var_v_color = '' OR var_v_color ~ '^#[0-9A-Fa-f]{6}$');
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_color IS 'Color de la variedad en hexadecimal (#RRGGBB) para gráficos y mapas.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_ui_id_casa_genetica IS 'Casa genética (obtentor) de la variedad.';

-- 6. Código corto del cultivo arándano (clave de integración; proyecciones aplica lo mismo) ---------------
INSERT INTO sch_auditoria.ta_bit_bitacora
    (bit_ui_id_bitacora, bit_v_entidad, bit_ui_id_registro, bit_v_operacion, bit_v_origen, bit_v_descripcion,
     bit_js_antes, bit_js_despues, bit_js_campos, bit_v_usuario_creacion, bit_v_usuario_modificacion)
SELECT '019ac0a0-0000-7000-8000-000000000041', 'CULTIVO', cul_ui_id_cultivo, 'MODIFICAR', 'SCRIPT', 'Cultivo ' || cul_v_nombre,
       '{"codigo": "ARANDANO"}'::jsonb, '{"codigo": "ARA"}'::jsonb, '["codigo"]'::jsonb, 'scn.mvp', 'scn.mvp'
  FROM sch_catalogo.tm_cul_cultivo WHERE cul_v_codigo = 'ARANDANO';
UPDATE sch_catalogo.tm_cul_cultivo SET cul_v_codigo = 'ARA', cul_v_usuario_modificacion = 'scn.mvp',
       cul_dt_fecha_modificacion = CURRENT_TIMESTAMP
 WHERE cul_v_codigo = 'ARANDANO';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_codigo IS 'Código corto del cultivo (UVA, ARA). También identifica a la unidad de negocio.';
