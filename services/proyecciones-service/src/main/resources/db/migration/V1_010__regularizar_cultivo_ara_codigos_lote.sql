/*------------------------------------------------------------------------------
Objeto       : Regularización proyecciones v2
Descripción  : Código ARA para arándano y códigos anteriores de lote en la réplica.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

UPDATE sch_replica.tm_rcp_campania SET rcp_v_cultivo_codigo = 'ARA', rcp_v_usuario_modificacion = 'scn.mvp' WHERE rcp_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_replica.tm_rva_variedad SET rva_v_cultivo_codigo = 'ARA', rva_v_usuario_modificacion = 'scn.mvp' WHERE rva_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_regla.tm_fco_factor_conversion SET fco_v_cultivo_codigo = 'ARA', fco_v_usuario_modificacion = 'scn.mvp' WHERE fco_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_importacion.tm_pla_plantilla_importacion SET pla_v_cultivo_codigo = 'ARA', pla_v_usuario_modificacion = 'scn.mvp' WHERE pla_v_cultivo_codigo = 'ARANDANO';

ALTER TABLE sch_replica.tm_rlc_lote_campania ADD COLUMN rlc_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_js_codigos_anteriores IS 'Códigos anteriores del lote; la importación los reconoce.';
