/*------------------------------------------------------------------------------
Objeto       : sch_consulta.uvw_proyeccion_lote
Descripción  : Proyección semanal por lote con datos del maestro replicado, para curvas y exportación.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

CREATE SCHEMA IF NOT EXISTS sch_consulta;
COMMENT ON SCHEMA sch_consulta IS 'Vistas de lectura para la API.';

CREATE VIEW sch_consulta.uvw_proyeccion_lote AS
SELECT pse.pse_ui_id_escenario       AS id_escenario,
       pse.pse_ui_id_lote_campania   AS id_lote_campania,
       rlc.rlc_v_fundo_nombre        AS fundo,
       rlc.rlc_v_sector_nombre       AS sector,
       rlc.rlc_v_lote_codigo         AS lote,
       rlc.rlc_v_variedad_nombre     AS variedad,
       pse.pse_d_semana_inicio       AS semana_inicio,
       pse.pse_v_etapa               AS etapa,
       pse.pse_de_cantidad_original  AS cantidad_original,
       pse.pse_de_cantidad           AS cantidad
FROM sch_escenario.tt_pse_proyeccion_semanal pse
JOIN sch_replica.tm_rlc_lote_campania rlc
  ON rlc.rlc_ui_id_lote_campania = pse.pse_ui_id_lote_campania
WHERE pse.pse_bo_flg_eliminacion = FALSE;

COMMENT ON VIEW sch_consulta.uvw_proyeccion_lote IS 'Proyección semanal por lote con fundo, sector y variedad del maestro.';
