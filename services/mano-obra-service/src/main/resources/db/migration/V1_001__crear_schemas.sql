/*------------------------------------------------------------------------------
Objeto       : Schemas
Descripción  : Schemas por dominio funcional de mano-obra-service.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE SCHEMA IF NOT EXISTS sch_catalogo;
CREATE SCHEMA IF NOT EXISTS sch_replica;
CREATE SCHEMA IF NOT EXISTS sch_auditoria;
COMMENT ON SCHEMA sch_catalogo IS 'Catálogos de mano de obra: áreas y labores.';
COMMENT ON SCHEMA sch_replica IS 'Copia de solo lectura del maestro agrícola (campañas, fundos, lotes), alimentada por Kafka.';
COMMENT ON SCHEMA sch_auditoria IS 'Bitácora de cambios de los catálogos de mano de obra.';
