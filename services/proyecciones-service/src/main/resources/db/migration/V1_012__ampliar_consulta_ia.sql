/*------------------------------------------------------------------------------
Objeto       : Consulta de IA sin límite
Descripción  : La consulta del planner al asistente de IA admite texto de cualquier largo.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

ALTER TABLE sch_escenario.ta_sia_sugerencia_ia ALTER COLUMN sia_v_consulta TYPE TEXT;
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_consulta IS 'Lo que escribió el usuario (sin límite de largo).';
