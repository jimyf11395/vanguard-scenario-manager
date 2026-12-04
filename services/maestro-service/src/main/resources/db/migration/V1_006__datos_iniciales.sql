/*------------------------------------------------------------------------------
Objeto       : Datos iniciales del maestro
Descripción  : Cultivos y catálogos NO_APLICA. Usuario de auditoría: responsable técnico del pase.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

INSERT INTO sch_catalogo.tm_cul_cultivo
    (cul_ui_id_cultivo, cul_v_codigo, cul_v_nombre, cul_v_unidad_comercial, cul_de_kg_unidad_comercial, cul_v_etiqueta_sector,
     cul_v_usuario_creacion, cul_v_usuario_modificacion)
VALUES
    ('019ac0a0-0000-7000-8000-000000000001', 'UVA', 'Uva de mesa', 'Caja 8.2 kg', 8.2000, 'Sector', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000002', 'ARANDANO', 'Arándano', 'Kg exportable', 1.0000, 'Equipo', 'scn.mvp', 'scn.mvp');

INSERT INTO sch_catalogo.tm_por_portainjerto
    (por_ui_id_portainjerto, por_ui_id_cultivo, por_v_codigo, por_v_nombre, por_v_usuario_creacion, por_v_usuario_modificacion)
VALUES
    ('019ac0a0-0000-7000-8000-000000000011', '019ac0a0-0000-7000-8000-000000000001', 'NO_APLICA', 'No aplica', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000012', '019ac0a0-0000-7000-8000-000000000002', 'NO_APLICA', 'No aplica', 'scn.mvp', 'scn.mvp');

INSERT INTO sch_catalogo.tm_sis_sistema
    (sis_ui_id_sistema, sis_ui_id_cultivo, sis_v_codigo, sis_v_nombre, sis_v_usuario_creacion, sis_v_usuario_modificacion)
VALUES
    ('019ac0a0-0000-7000-8000-000000000021', '019ac0a0-0000-7000-8000-000000000001', 'NO_APLICA', 'No definido', 'scn.mvp', 'scn.mvp'),
    ('019ac0a0-0000-7000-8000-000000000022', '019ac0a0-0000-7000-8000-000000000002', 'NO_APLICA', 'No definido', 'scn.mvp', 'scn.mvp');
