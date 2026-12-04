/*------------------------------------------------------------------------------
Objeto       : Datos iniciales de proyección
Descripción  : Factores de conversión y plantillas de importación.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

-- Uva: el Excel GOA calcula cajas = kg campo x 0.78 / 8.4 y cada caja pesa 8.2 kg nominales.
--      kg exportable = cajas x 8.2  ->  kg campo = kg exportable x 8.4 / (0.78 x 8.2) = 1.313321
-- Arándano: kg MP = kg campo x 0.61 (promedio de la hoja Kgs MP a Proceso); kg PT = kg MP x 0.90.
INSERT INTO sch_regla.tm_fco_factor_conversion
    (fco_ui_id_factor_conversion, fco_v_cultivo_codigo, fco_v_etapa_origen, fco_v_etapa_destino, fco_de_factor, fco_v_descripcion,
     fco_v_usuario_creacion, fco_v_usuario_modificacion)
VALUES
    ('019ac0a0-0000-7000-8000-000000000101', 'UVA', 'KG_EXPORTABLE', 'KG_CAMPO', 1.313321, 'Excel GOA: cajas = kg x 0.78 / 8.4; caja 8.2 kg', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000102', 'ARANDANO', 'KG_CAMPO', 'KG_PROCESO', 0.610000, 'Promedio campaña hoja Kgs MP a Proceso', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000103', 'ARANDANO', 'KG_PROCESO', 'KG_EXPORTABLE', 0.900000, 'Factor exportación hoja Kgs PT Export', 'scn.mvp', 'scn.mvp');

INSERT INTO sch_importacion.tm_pla_plantilla_importacion
    (pla_ui_id_plantilla_importacion, pla_v_codigo, pla_v_nombre, pla_v_cultivo_codigo, pla_v_etapa_captura, pla_v_unidad_captura,
     pla_v_hoja_sugerida, pla_v_descripcion, pla_v_usuario_creacion, pla_v_usuario_modificacion)
VALUES
    ('019ac0a0-0000-7000-8000-000000000201', 'ESTANDAR_V1', 'Plantilla estándar de proyección', 'TODOS', 'KG_CAMPO', 'KG',
     'proyeccion', 'Formato único para uva y arándano: una fila por lote, fechas de poda y cosecha, semanas por fecha de lunes.', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000202', 'GOA_CAJAS_V1', 'GOA · cajas de exportación', 'UVA', 'KG_EXPORTABLE', 'UNIDAD_COMERCIAL',
     'FC OCT', 'Formato actual de uva GOA: encabezado en fila 6, Pruning Date, Cyanamide Date, Harvest y cajas por semana.', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000203', 'PISCU_KG_V1', 'Piscu · kg brutos de campo', 'ARANDANO', 'KG_CAMPO', 'KG',
     'kgs Brutos', 'Formato actual de arándano Piscu: Equipo, Lote, Variedad, semana de poda y kg brutos por semana.', 'scn.mvp', 'scn.mvp');
