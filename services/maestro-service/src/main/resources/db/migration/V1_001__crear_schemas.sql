/*------------------------------------------------------------------------------
Objeto       : Schemas
Descripción  : Schemas por dominio funcional de maestro-service.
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
CREATE SCHEMA IF NOT EXISTS sch_organizacion;
CREATE SCHEMA IF NOT EXISTS sch_campania;
CREATE SCHEMA IF NOT EXISTS sch_integracion;
COMMENT ON SCHEMA sch_catalogo IS 'Catálogos: cultivos, variedades, alias, portainjertos y sistemas.';
COMMENT ON SCHEMA sch_organizacion IS 'Estructura física: unidades de negocio, fundos, sectores y lotes.';
COMMENT ON SCHEMA sch_campania IS 'Campañas y configuración de lotes por campaña.';
COMMENT ON SCHEMA sch_integracion IS 'Outbox de eventos hacia Kafka.';
