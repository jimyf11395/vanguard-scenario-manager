/*------------------------------------------------------------------------------
Objeto       : sch_replica.tm_rlc_lote_campania
Descripción  : Códigos anteriores del lote en la réplica.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

ALTER TABLE sch_replica.tm_rlc_lote_campania ADD COLUMN rlc_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_js_codigos_anteriores IS 'Códigos anteriores del lote.';
