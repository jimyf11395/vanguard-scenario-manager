/*------------------------------------------------------------------------------
Objeto       : sch_catalogo.tm_var_variedad
Descripción  : Color de la variedad como lista: ROJA, VERDE, NEGRA o vacío.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

ALTER TABLE sch_catalogo.tm_var_variedad DROP CONSTRAINT ck_tm_var_variedad_var_v_color;
UPDATE sch_catalogo.tm_var_variedad SET var_v_color = '', var_v_usuario_modificacion = 'scn.mvp',
       var_dt_fecha_modificacion = CURRENT_TIMESTAMP
 WHERE var_v_color NOT IN ('', 'ROJA', 'VERDE', 'NEGRA');
ALTER TABLE sch_catalogo.tm_var_variedad ALTER COLUMN var_v_color TYPE VARCHAR(10);
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT ck_tm_var_variedad_var_v_color
    CHECK (var_v_color IN ('', 'ROJA', 'VERDE', 'NEGRA'));
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_color IS 'Color de la variedad: ROJA, VERDE, NEGRA o vacío (sin color).';
