/*------------------------------------------------------------------------------
Objeto       : Schemas
Descripción  : Schemas por dominio funcional de proyecciones-service.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/
CREATE SCHEMA IF NOT EXISTS sch_replica;
CREATE SCHEMA IF NOT EXISTS sch_regla;
CREATE SCHEMA IF NOT EXISTS sch_importacion;
CREATE SCHEMA IF NOT EXISTS sch_escenario;
CREATE SCHEMA IF NOT EXISTS sch_integracion;
COMMENT ON SCHEMA sch_replica IS 'Copia de solo lectura del maestro agrícola, alimentada por Kafka.';
COMMENT ON SCHEMA sch_regla IS 'Reglas de transformación: factores de conversión.';
COMMENT ON SCHEMA sch_importacion IS 'Plantillas, archivos, importaciones y staging.';
COMMENT ON SCHEMA sch_escenario IS 'Escenarios, eventos, proyección semanal y ajustes.';
COMMENT ON SCHEMA sch_integracion IS 'Outbox de eventos hacia Kafka.';
