/*------------------------------------------------------------------------------
Objeto       : Datos iniciales de mano de obra
Descripción  : Áreas y labores iniciales.
Autor        : scn.mvp
Fecha        : 26/11/2026
Proyecto     : Vanguard Scenario Manager
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           26/11/2026    scn.mvp        Creación del objeto.
------------------------------------------------------------------------------*/

INSERT INTO sch_catalogo.tm_are_area_labor (are_ui_id_area_labor, are_v_codigo, are_v_nombre, are_bo_flg_usa_lote, are_v_usuario_creacion, are_v_usuario_modificacion)
VALUES ('019ac0a0-0000-7000-8000-000000000301', 'CAM', 'Campo', TRUE, 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000302', 'PAC', 'Packing', FALSE, 'scn.mvp', 'scn.mvp');

INSERT INTO sch_catalogo.tm_lab_labor (lab_ui_id_labor, lab_ui_id_area_labor, lab_v_codigo, lab_v_nombre, lab_v_unidad_rendimiento,
       lab_v_usuario_creacion, lab_v_usuario_modificacion)
VALUES ('019ac0a0-0000-7000-8000-000000000311', '019ac0a0-0000-7000-8000-000000000301', 'POD', 'Poda', 'plantas', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000312', '019ac0a0-0000-7000-8000-000000000301', 'RAL', 'Raleo', 'plantas', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000313', '019ac0a0-0000-7000-8000-000000000301', 'COS', 'Cosecha', 'kg', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000314', '019ac0a0-0000-7000-8000-000000000301', 'LIM', 'Limpia', 'plantas', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000321', '019ac0a0-0000-7000-8000-000000000302', 'SEL', 'Selección', 'kg', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000322', '019ac0a0-0000-7000-8000-000000000302', 'PES', 'Pesado', 'kg', 'scn.mvp', 'scn.mvp'),
       ('019ac0a0-0000-7000-8000-000000000323', '019ac0a0-0000-7000-8000-000000000302', 'EMB', 'Embalaje', 'cajas', 'scn.mvp', 'scn.mvp');
