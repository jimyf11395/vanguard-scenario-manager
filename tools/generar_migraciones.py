"""Genera las migraciones Flyway de ambos servicios siguiendo el
Lineamiento de Buenas Prácticas y Nomenclatura para Objetos de BD Relacionales v1.0.

Uso: python3 tools/generar_migraciones.py
El SQL generado se versiona; este script solo evita errores de tipeo en las
columnas de auditoría, constraints e índices.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
AUTOR = "scn.mvp"
FECHA = "26/11/2026"
PROYECTO = "Vanguard Scenario Manager"


def cabecera(objeto, descripcion):
    return f"""/*------------------------------------------------------------------------------
Objeto       : {objeto}
Descripción  : {descripcion}
Autor        : {AUTOR}
Fecha        : {FECHA}
Proyecto     : {PROYECTO}
------------------------------------------------------------------------------
Historial de cambios
------------------------------------------------------------------------------
Etiqueta     Fecha         Autor          Descripción
@1           {FECHA}    {AUTOR}        Creación del objeto.
------------------------------------------------------------------------------*/
"""


def auditoria(p):
    return [
        (f"{p}_v_usuario_creacion", "VARCHAR(50)", "NOT NULL DEFAULT SESSION_USER", "Usuario que creó el registro."),
        (f"{p}_dt_fecha_creacion", "TIMESTAMP WITHOUT TIME ZONE", "NOT NULL DEFAULT CURRENT_TIMESTAMP", "Fecha y hora de creación."),
        (f"{p}_v_usuario_modificacion", "VARCHAR(50)", "NOT NULL DEFAULT SESSION_USER", "Usuario de la última modificación."),
        (f"{p}_dt_fecha_modificacion", "TIMESTAMP WITHOUT TIME ZONE", "NOT NULL DEFAULT CURRENT_TIMESTAMP", "Fecha y hora de la última modificación."),
        (f"{p}_v_usuario_eliminacion", "VARCHAR(50)", "NOT NULL DEFAULT ''", "Usuario que realizó la eliminación lógica."),
        (f"{p}_dt_fecha_eliminacion", "TIMESTAMP WITHOUT TIME ZONE", "NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00'", "Fecha de eliminación lógica."),
        (f"{p}_v_ip", "VARCHAR(40)", "NOT NULL DEFAULT COALESCE(HOST(inet_client_addr()), '')", "IP desde la que se realizó la última operación."),
        (f"{p}_bo_flg_eliminacion", "BOOLEAN", "NOT NULL DEFAULT FALSE", "Indicador de eliminación lógica."),
    ]


class T:
    def __init__(self, schema, nombre, p, comentario, cols, pk, fks=(), uqs=(), cks=(), idx=()):
        self.schema, self.nombre, self.p, self.comentario = schema, nombre, p, comentario
        self.cols, self.pk, self.fks, self.uqs, self.cks, self.idx = cols, pk, fks, uqs, cks, idx

    def full(self):
        return f"{self.schema}.{self.nombre}"

    def sql(self, tablas):
        cols = list(self.cols) + auditoria(self.p)
        w = max(len(c[0]) for c in cols) + 2
        lineas = [f"    {c[0].ljust(w)}{c[1]} {c[2]}".rstrip() for c in cols]
        cons = [f"    CONSTRAINT pk_{self.nombre} PRIMARY KEY ({self.pk})"]
        for col, ref in self.fks:
            rt = tablas[ref]
            cons.append(f"    CONSTRAINT fk_{self.nombre}_{rt.nombre} FOREIGN KEY ({col})\n        REFERENCES {rt.full()} ({rt.pk})")
        for nombre_col, expr in self.cks:
            cons.append(f"    CONSTRAINT ck_{self.nombre}_{nombre_col} CHECK ({expr})")
        s = cabecera(self.full(), self.comentario)
        s += f"CREATE TABLE {self.full()} (\n" + ",\n".join(lineas + cons) + "\n);\n\n"
        n = 1
        for cols_uq in self.uqs:
            s += (f"CREATE UNIQUE INDEX idx_btu_{self.nombre}_{n:02d}\n    ON {self.full()} ({cols_uq})\n"
                  f"    WHERE {self.p}_bo_flg_eliminacion = FALSE;\n")
            n += 1
        m = 1
        for kind, cols_ix, where in self.idx:
            s += f"CREATE INDEX idx_{kind}_{self.nombre}_{m:02d}\n    ON {self.full()} {'USING gin ' if kind == 'gin' else ''}({cols_ix})"
            s += f"\n    WHERE {where};\n" if where else ";\n"
            m += 1
        s += f"\nCOMMENT ON TABLE {self.full()} IS '{self.comentario}';\n"
        for c in cols:
            s += f"COMMENT ON COLUMN {self.full()}.{c[0]} IS '{c[3]}';\n"
        return s + "\n"


def U(name, desc):
    return (name, "UUID", "NOT NULL", desc)


def V(name, n, desc, default="''"):
    return (name, f"VARCHAR({n})", f"NOT NULL DEFAULT {default}" if default is not None else "NOT NULL", desc)


# ------------------------------------------------------------------ maestro
M = {}
def add(d, t): d[t.nombre] = t

add(M, T("sch_catalogo", "tm_cul_cultivo", "cul", "Cultivos gestionados (uva, arándano).", [
    U("cul_ui_id_cultivo", "Identificador del cultivo (UUID v7)."),
    V("cul_v_codigo", 20, "Código del cultivo (UVA, ARANDANO).", None),
    V("cul_v_nombre", 100, "Nombre del cultivo.", None),
    V("cul_v_unidad_comercial", 50, "Unidad comercial de venta (ej. Caja 8.2 kg).", None),
    ("cul_de_kg_unidad_comercial", "NUMERIC(10,4)", "NOT NULL DEFAULT 1", "Kg por unidad comercial."),
    V("cul_v_etiqueta_sector", 30, "Cómo se llama el nivel sector en este cultivo (Equipo, Sector).", "'Sector'"),
], "cul_ui_id_cultivo", uqs=["cul_v_codigo"], cks=[("cul_de_kg_unidad_comercial", "cul_de_kg_unidad_comercial > 0")]))

add(M, T("sch_catalogo", "tm_var_variedad", "var", "Variedades por cultivo.", [
    U("var_ui_id_variedad", "Identificador de la variedad (UUID v7)."),
    U("var_ui_id_cultivo", "Cultivo al que pertenece la variedad."),
    V("var_v_codigo", 30, "Código de la variedad.", None),
    V("var_v_nombre", 100, "Nombre comercial de la variedad.", None),
], "var_ui_id_variedad", fks=[("var_ui_id_cultivo", "tm_cul_cultivo")], uqs=["var_ui_id_cultivo, var_v_codigo"]))

add(M, T("sch_catalogo", "tm_ali_alias", "ali", "Textos alternativos con que una entidad aparece en los Excel.", [
    U("ali_ui_id_alias", "Identificador del alias (UUID v7)."),
    V("ali_v_entidad", 30, "Tipo de entidad (VARIEDAD).", None),
    U("ali_ui_id_entidad", "Identificador de la entidad referida."),
    V("ali_v_valor_origen", 150, "Texto tal como aparece en el origen.", None),
    V("ali_v_valor_normalizado", 150, "Texto en minúsculas sin espacios ni signos, usado para resolver.", None),
], "ali_ui_id_alias", uqs=["ali_v_entidad, ali_v_valor_normalizado"], idx=[("bt", "ali_ui_id_entidad", None)]))

for nom, p, desc in [("tm_por_portainjerto", "por", "Portainjertos por cultivo."), ("tm_sis_sistema", "sis", "Sistemas de cultivo o conducción por cultivo.")]:
    add(M, T("sch_catalogo", nom, p, desc, [
        U(f"{p}_ui_id_{nom[7:]}", "Identificador (UUID v7)."),
        U(f"{p}_ui_id_cultivo", "Cultivo al que pertenece."),
        V(f"{p}_v_codigo", 30, "Código.", None),
        V(f"{p}_v_nombre", 100, "Nombre.", None),
    ], f"{p}_ui_id_{nom[7:]}", fks=[(f"{p}_ui_id_cultivo", "tm_cul_cultivo")], uqs=[f"{p}_ui_id_cultivo, {p}_v_codigo"]))

add(M, T("sch_organizacion", "tm_une_unidad_negocio", "une", "Unidades de negocio o proyectos (GOA, Piscu).", [
    U("une_ui_id_unidad_negocio", "Identificador de la unidad de negocio (UUID v7)."),
    V("une_v_codigo", 20, "Código de la unidad de negocio.", None),
    V("une_v_nombre", 100, "Nombre de la unidad de negocio.", None),
], "une_ui_id_unidad_negocio", uqs=["une_v_codigo"]))

add(M, T("sch_organizacion", "tm_fun_fundo", "fun", "Fundos agrícolas.", [
    U("fun_ui_id_fundo", "Identificador del fundo (UUID v7)."),
    U("fun_ui_id_unidad_negocio", "Unidad de negocio dueña del fundo."),
    V("fun_v_codigo", 30, "Código del fundo.", None),
    V("fun_v_nombre", 100, "Nombre del fundo.", None),
], "fun_ui_id_fundo", fks=[("fun_ui_id_unidad_negocio", "tm_une_unidad_negocio")], uqs=["fun_ui_id_unidad_negocio, fun_v_codigo"]))

add(M, T("sch_organizacion", "tm_sec_sector", "sec", "Agrupación de lotes dentro de un fundo (equipo, módulo). GENERAL por defecto.", [
    U("sec_ui_id_sector", "Identificador del sector (UUID v7)."),
    U("sec_ui_id_fundo", "Fundo al que pertenece el sector."),
    V("sec_v_codigo", 30, "Código del sector (E01, GENERAL).", None),
    V("sec_v_nombre", 100, "Nombre del sector.", None),
], "sec_ui_id_sector", fks=[("sec_ui_id_fundo", "tm_fun_fundo")], uqs=["sec_ui_id_fundo, sec_v_codigo"]))

add(M, T("sch_organizacion", "tm_lot_lote", "lot", "Maestro de lotes agrícolas.", [
    U("lot_ui_id_lote", "Identificador del lote (UUID v7)."),
    U("lot_ui_id_fundo", "Fundo al que pertenece el lote."),
    U("lot_ui_id_sector", "Sector al que pertenece el lote."),
    V("lot_v_codigo", 30, "Código del lote (CH01, L01).", None),
    ("lot_de_area_ha", "NUMERIC(10,4)", "NOT NULL", "Área total del lote en hectáreas."),
    ("lot_d_fecha_plantacion", "DATE", "NOT NULL DEFAULT DATE '1900-01-01'", "Fecha de plantación (1900-01-01 si no se conoce)."),
    ("lot_bo_flg_activo", "BOOLEAN", "NOT NULL DEFAULT TRUE", "Indica si el lote está activo."),
], "lot_ui_id_lote", fks=[("lot_ui_id_fundo", "tm_fun_fundo"), ("lot_ui_id_sector", "tm_sec_sector")],
   uqs=["lot_ui_id_fundo, lot_v_codigo"], cks=[("lot_de_area_ha", "lot_de_area_ha > 0")], idx=[("bt", "lot_ui_id_sector", None)]))

add(M, T("sch_campania", "tm_cam_campania", "cam", "Campañas por cultivo y unidad de negocio.", [
    U("cam_ui_id_campania", "Identificador de la campaña (UUID v7)."),
    U("cam_ui_id_cultivo", "Cultivo de la campaña."),
    U("cam_ui_id_unidad_negocio", "Unidad de negocio de la campaña."),
    V("cam_v_codigo", 20, "Código de la campaña (2026-27).", None),
    V("cam_v_nombre", 100, "Nombre descriptivo de la campaña.", None),
    ("cam_d_fecha_inicio", "DATE", "NOT NULL", "Fecha de inicio de la campaña."),
    ("cam_d_fecha_fin", "DATE", "NOT NULL", "Fecha de fin de la campaña."),
    V("cam_v_estado", 20, "Estado de la campaña (ABIERTA, CERRADA).", "'ABIERTA'"),
], "cam_ui_id_campania", fks=[("cam_ui_id_cultivo", "tm_cul_cultivo"), ("cam_ui_id_unidad_negocio", "tm_une_unidad_negocio")],
   uqs=["cam_ui_id_cultivo, cam_ui_id_unidad_negocio, cam_v_codigo"],
   cks=[("cam_d_fecha_fin", "cam_d_fecha_fin > cam_d_fecha_inicio"), ("cam_v_estado", "cam_v_estado IN ('ABIERTA', 'CERRADA')")]))

add(M, T("sch_campania", "tm_lca_lote_campania", "lca", "Configuración de cada lote en una campaña (variedad, área productiva, edad).", [
    U("lca_ui_id_lote_campania", "Identificador del lote por campaña (UUID v7)."),
    U("lca_ui_id_lote", "Lote configurado."),
    U("lca_ui_id_campania", "Campaña de la configuración."),
    U("lca_ui_id_variedad", "Variedad plantada en la campaña."),
    U("lca_ui_id_portainjerto", "Portainjerto (NO_APLICA si el cultivo no usa)."),
    U("lca_ui_id_sistema", "Sistema de cultivo (NO_APLICA si no se define)."),
    ("lca_de_area_productiva_ha", "NUMERIC(10,4)", "NOT NULL", "Área productiva en la campaña, en hectáreas."),
    ("lca_i_plantas_totales", "INTEGER", "NOT NULL DEFAULT 0", "Plantas totales del lote."),
    ("lca_si_anio_productivo", "SMALLINT", "NOT NULL DEFAULT 0", "Año productivo (0 si no se conoce)."),
    V("lca_v_estado_productivo", 20, "Estado productivo (1st year, 2nd year, Mature)."),
    ("lca_js_atributos", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Atributos propios del cultivo, validados por esquema."),
], "lca_ui_id_lote_campania",
   fks=[("lca_ui_id_lote", "tm_lot_lote"), ("lca_ui_id_campania", "tm_cam_campania"), ("lca_ui_id_variedad", "tm_var_variedad"),
        ("lca_ui_id_portainjerto", "tm_por_portainjerto"), ("lca_ui_id_sistema", "tm_sis_sistema")],
   uqs=["lca_ui_id_lote, lca_ui_id_campania"], cks=[("lca_de_area_productiva_ha", "lca_de_area_productiva_ha >= 0")],
   idx=[("bt", "lca_ui_id_campania", None), ("gin", "lca_js_atributos", None)]))

def outbox():
    return T("sch_integracion", "tt_out_evento_salida", "out", "Outbox de eventos pendientes de publicar en Kafka.", [
        U("out_ui_id_evento_salida", "Identificador del evento (UUID v7)."),
        V("out_v_topico", 100, "Tópico Kafka de destino.", None),
        V("out_v_clave", 100, "Clave del mensaje Kafka.", None),
        ("out_js_payload", "JSONB", "NOT NULL", "Contenido del evento."),
        ("out_bo_flg_enviado", "BOOLEAN", "NOT NULL DEFAULT FALSE", "Indica si ya se publicó en Kafka."),
        ("out_dt_fecha_envio", "TIMESTAMP WITHOUT TIME ZONE", "NOT NULL DEFAULT TIMESTAMP '1900-01-01 00:00:00'", "Fecha de publicación en Kafka."),
    ], "out_ui_id_evento_salida", idx=[("bt", "out_dt_fecha_creacion", "out_bo_flg_enviado = FALSE")])

add(M, outbox())

# ------------------------------------------------------------------ proyeccion
P = {}
add(P, T("sch_replica", "tm_rcp_campania", "rcp", "Réplica de campañas del maestro agrícola (vía Kafka).", [
    U("rcp_ui_id_campania", "Identificador de la campaña en el maestro."),
    V("rcp_v_codigo", 20, "Código de la campaña.", None),
    V("rcp_v_nombre", 100, "Nombre de la campaña.", None),
    V("rcp_v_cultivo_codigo", 20, "Código del cultivo.", None),
    V("rcp_v_cultivo_nombre", 100, "Nombre del cultivo.", None),
    V("rcp_v_unidad_negocio", 100, "Nombre de la unidad de negocio.", None),
    ("rcp_d_fecha_inicio", "DATE", "NOT NULL", "Inicio de la campaña."),
    ("rcp_d_fecha_fin", "DATE", "NOT NULL", "Fin de la campaña."),
    V("rcp_v_estado", 20, "Estado de la campaña.", None),
    V("rcp_v_unidad_comercial", 50, "Unidad comercial del cultivo.", None),
    ("rcp_de_kg_unidad_comercial", "NUMERIC(10,4)", "NOT NULL", "Kg por unidad comercial."),
    V("rcp_v_etiqueta_sector", 30, "Etiqueta del nivel sector en el cultivo.", None),
], "rcp_ui_id_campania"))

add(P, T("sch_replica", "tm_rva_variedad", "rva", "Réplica de variedades y alias del maestro (vía Kafka).", [
    U("rva_ui_id_variedad", "Identificador de la variedad en el maestro."),
    V("rva_v_cultivo_codigo", 20, "Código del cultivo.", None),
    V("rva_v_codigo", 30, "Código de la variedad.", None),
    V("rva_v_nombre", 100, "Nombre de la variedad.", None),
    ("rva_js_alias", "JSONB", "NOT NULL DEFAULT '[]'::jsonb", "Alias normalizados de la variedad."),
], "rva_ui_id_variedad", idx=[("gin", "rva_js_alias", None)]))

add(P, T("sch_replica", "tm_rlc_lote_campania", "rlc", "Réplica desnormalizada de lotes por campaña (vía Kafka). Sin FK a la réplica de campañas porque los tópicos llegan sin orden garantizado.", [
    U("rlc_ui_id_lote_campania", "Identificador del lote por campaña en el maestro."),
    U("rlc_ui_id_campania", "Campaña."),
    U("rlc_ui_id_lote", "Lote."),
    V("rlc_v_fundo_codigo", 30, "Código del fundo.", None),
    V("rlc_v_fundo_nombre", 100, "Nombre del fundo.", None),
    V("rlc_v_sector_codigo", 30, "Código del sector.", None),
    V("rlc_v_sector_nombre", 100, "Nombre del sector.", None),
    V("rlc_v_lote_codigo", 30, "Código del lote.", None),
    ("rlc_de_area_ha", "NUMERIC(10,4)", "NOT NULL", "Área productiva en hectáreas."),
    U("rlc_ui_id_variedad", "Variedad del lote en la campaña."),
    V("rlc_v_variedad_nombre", 100, "Nombre de la variedad.", None),
    ("rlc_si_anio_productivo", "SMALLINT", "NOT NULL DEFAULT 0", "Año productivo."),
], "rlc_ui_id_lote_campania", idx=[("bt", "rlc_ui_id_campania, rlc_v_lote_codigo", None)]))

add(P, T("sch_regla", "tm_fco_factor_conversion", "fco", "Factores para pasar de una etapa de volumen a otra (kg campo, proceso, exportable).", [
    U("fco_ui_id_factor_conversion", "Identificador del factor (UUID v7)."),
    V("fco_v_cultivo_codigo", 20, "Código del cultivo.", None),
    V("fco_v_etapa_origen", 20, "Etapa de origen (KG_CAMPO, KG_PROCESO, KG_EXPORTABLE).", None),
    V("fco_v_etapa_destino", 20, "Etapa de destino.", None),
    ("fco_de_factor", "NUMERIC(12,6)", "NOT NULL", "Multiplicador origen a destino."),
    V("fco_v_descripcion", 250, "Origen del factor."),
], "fco_ui_id_factor_conversion", uqs=["fco_v_cultivo_codigo, fco_v_etapa_origen, fco_v_etapa_destino"],
   cks=[("fco_de_factor", "fco_de_factor > 0")]))

add(P, T("sch_importacion", "tm_pla_plantilla_importacion", "pla", "Formatos de Excel aceptados por la importación.", [
    U("pla_ui_id_plantilla_importacion", "Identificador de la plantilla (UUID v7)."),
    V("pla_v_codigo", 30, "Código de la plantilla.", None),
    V("pla_v_nombre", 100, "Nombre de la plantilla.", None),
    V("pla_v_cultivo_codigo", 20, "Cultivo al que aplica (TODOS si es estándar).", None),
    V("pla_v_etapa_captura", 20, "Etapa que trae el Excel.", None),
    V("pla_v_unidad_captura", 20, "Unidad que trae el Excel (KG, UNIDAD_COMERCIAL).", None),
    V("pla_v_hoja_sugerida", 50, "Hoja que se propone por defecto."),
    V("pla_v_descripcion", 500, "Descripción del formato."),
], "pla_ui_id_plantilla_importacion", uqs=["pla_v_codigo"]))

add(P, T("sch_importacion", "tt_arc_archivo", "arc", "Metadatos de archivos subidos. El contenido vive en almacenamiento de archivos, no en la base de datos.", [
    U("arc_ui_id_archivo", "Identificador del archivo (UUID v7)."),
    V("arc_v_nombre_original", 255, "Nombre del archivo subido.", None),
    V("arc_v_proveedor", 30, "Proveedor de almacenamiento (FILESYSTEM, S3).", None),
    V("arc_v_ruta_almacenamiento", 500, "Ruta o clave del archivo en el almacenamiento.", None),
    ("arc_c_hash_sha256", "CHAR(64)", "NOT NULL", "Hash SHA-256 del contenido."),
    ("arc_bi_tamanio_bytes", "BIGINT", "NOT NULL", "Tamaño en bytes."),
    V("arc_v_tipo_mime", 100, "Tipo MIME declarado."),
], "arc_ui_id_archivo", idx=[("bt", "arc_c_hash_sha256", None)]))

add(P, T("sch_escenario", "tt_esc_escenario", "esc", "Escenarios de proyección (presupuesto o forecast) por campaña.", [
    U("esc_ui_id_escenario", "Identificador del escenario (UUID v7)."),
    U("esc_ui_id_campania", "Campaña del escenario."),
    V("esc_v_tipo", 20, "Tipo (PRESUPUESTO, FORECAST).", None),
    ("esc_d_fecha_corte", "DATE", "NOT NULL", "Fecha de corte de la proyección."),
    ("esc_si_version", "SMALLINT", "NOT NULL DEFAULT 1", "Versión correlativa para el mismo tipo y corte."),
    V("esc_v_nombre", 100, "Nombre estándar generado (ej. FC 2026-10 v1).", None),
    V("esc_v_nombre_origen", 100, "Nombre con que se conocía en el Excel (ej. FC OCT, V9.0)."),
    V("esc_v_estado", 20, "Estado (BORRADOR, VALIDADO, PUBLICADO, ARCHIVADO).", "'BORRADOR'"),
    V("esc_v_etapa_base", 20, "Etapa en la que se guarda el volumen.", None),
], "esc_ui_id_escenario", uqs=["esc_ui_id_campania, esc_v_tipo, esc_d_fecha_corte, esc_si_version"],
   cks=[("esc_v_tipo", "esc_v_tipo IN ('PRESUPUESTO', 'FORECAST')"),
        ("esc_v_estado", "esc_v_estado IN ('BORRADOR', 'VALIDADO', 'PUBLICADO', 'ARCHIVADO')")],
   idx=[("bt", "esc_ui_id_campania", None)]))

add(P, T("sch_escenario", "ta_ees_escenario_estado", "ees", "Historial de cambios de estado de los escenarios.", [
    U("ees_ui_id_escenario_estado", "Identificador del cambio (UUID v7)."),
    U("ees_ui_id_escenario", "Escenario."),
    V("ees_v_estado_anterior", 20, "Estado anterior."),
    V("ees_v_estado_nuevo", 20, "Estado nuevo.", None),
    V("ees_v_comentario", 500, "Comentario del cambio."),
], "ees_ui_id_escenario_estado", fks=[("ees_ui_id_escenario", "tt_esc_escenario")], idx=[("bt", "ees_ui_id_escenario", None)]))

add(P, T("sch_importacion", "tt_imp_importacion", "imp", "Importaciones de Excel de proyección.", [
    U("imp_ui_id_importacion", "Identificador de la importación (UUID v7)."),
    U("imp_ui_id_escenario", "Escenario que alimenta."),
    U("imp_ui_id_plantilla_importacion", "Plantilla usada para leer el Excel."),
    U("imp_ui_id_archivo", "Archivo de origen."),
    V("imp_v_hoja", 100, "Hoja leída.", None),
    V("imp_v_estado", 20, "Estado (VALIDADA, CONFIRMADA, DESCARTADA).", "'VALIDADA'"),
    ("imp_i_filas_total", "INTEGER", "NOT NULL DEFAULT 0", "Filas leídas."),
    ("imp_i_filas_ok", "INTEGER", "NOT NULL DEFAULT 0", "Filas sin observaciones."),
    ("imp_i_filas_advertencia", "INTEGER", "NOT NULL DEFAULT 0", "Filas con advertencias."),
    ("imp_i_filas_error", "INTEGER", "NOT NULL DEFAULT 0", "Filas con error (no se cargan)."),
    ("imp_i_lotes_sin_proyeccion", "INTEGER", "NOT NULL DEFAULT 0", "Lotes del maestro sin fila en el Excel."),
], "imp_ui_id_importacion",
   fks=[("imp_ui_id_escenario", "tt_esc_escenario"), ("imp_ui_id_plantilla_importacion", "tm_pla_plantilla_importacion"), ("imp_ui_id_archivo", "tt_arc_archivo")],
   cks=[("imp_v_estado", "imp_v_estado IN ('VALIDADA', 'CONFIRMADA', 'DESCARTADA')")], idx=[("bt", "imp_ui_id_escenario", None)]))

add(P, T("sch_importacion", "tx_ifi_importacion_fila", "ifi", "Staging: filas leídas del Excel con su resultado de validación.", [
    U("ifi_ui_id_importacion_fila", "Identificador de la fila (UUID v7)."),
    U("ifi_ui_id_importacion", "Importación."),
    ("ifi_i_fila_excel", "INTEGER", "NOT NULL", "Número de fila en el Excel."),
    V("ifi_v_fundo", 100, "Fundo tal como viene en el Excel."),
    V("ifi_v_sector", 100, "Sector tal como viene en el Excel."),
    V("ifi_v_lote", 50, "Lote tal como viene en el Excel."),
    V("ifi_v_variedad", 150, "Variedad tal como viene en el Excel."),
    ("ifi_ui_id_lote_campania", "UUID", "NULL", "Lote resuelto en el maestro. NULL cuando no se pudo resolver (fila con error)."),
    V("ifi_v_severidad", 20, "Resultado (OK, ADVERTENCIA, ERROR).", None),
    ("ifi_js_mensajes", "JSONB", "NOT NULL DEFAULT '[]'::jsonb", "Mensajes de validación."),
    ("ifi_js_datos", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Eventos y volumen semanal normalizados."),
], "ifi_ui_id_importacion_fila", fks=[("ifi_ui_id_importacion", "tt_imp_importacion")],
   cks=[("ifi_v_severidad", "ifi_v_severidad IN ('OK', 'ADVERTENCIA', 'ERROR')")], idx=[("bt", "ifi_ui_id_importacion", None)]))

add(P, T("sch_escenario", "tt_efe_evento_fenologico", "efe", "Eventos fenológicos proyectados por lote (poda, cianamida, cosecha).", [
    U("efe_ui_id_evento_fenologico", "Identificador del evento (UUID v7)."),
    U("efe_ui_id_escenario", "Escenario."),
    U("efe_ui_id_lote_campania", "Lote por campaña."),
    V("efe_v_tipo", 20, "Tipo (PODA, CIANAMIDA, INICIO_COSECHA, FIN_COSECHA).", None),
    ("efe_d_fecha", "DATE", "NOT NULL", "Fecha del evento."),
    V("efe_v_origen", 20, "Origen (IMPORTADO, CALCULADO).", None),
], "efe_ui_id_evento_fenologico", fks=[("efe_ui_id_escenario", "tt_esc_escenario"), ("efe_ui_id_lote_campania", "tm_rlc_lote_campania")],
   uqs=["efe_ui_id_escenario, efe_ui_id_lote_campania, efe_v_tipo"]))

add(P, T("sch_escenario", "tt_pse_proyeccion_semanal", "pse", "Volumen proyectado por lote y semana, en kg de la etapa base del escenario.", [
    U("pse_ui_id_proyeccion_semanal", "Identificador (UUID v7)."),
    U("pse_ui_id_escenario", "Escenario."),
    U("pse_ui_id_lote_campania", "Lote por campaña."),
    ("pse_d_semana_inicio", "DATE", "NOT NULL", "Lunes de la semana."),
    V("pse_v_etapa", 20, "Etapa del volumen (KG_CAMPO, KG_PROCESO, KG_EXPORTABLE).", None),
    ("pse_de_cantidad_original", "NUMERIC(14,4)", "NOT NULL", "Kg importados del Excel."),
    ("pse_de_cantidad", "NUMERIC(14,4)", "NOT NULL", "Kg después de aplicar los ajustes del simulador."),
], "pse_ui_id_proyeccion_semanal", fks=[("pse_ui_id_escenario", "tt_esc_escenario"), ("pse_ui_id_lote_campania", "tm_rlc_lote_campania")],
   uqs=["pse_ui_id_escenario, pse_ui_id_lote_campania, pse_d_semana_inicio, pse_v_etapa"],
   cks=[("pse_d_semana_inicio", "EXTRACT(ISODOW FROM pse_d_semana_inicio) = 1"), ("pse_de_cantidad", "pse_de_cantidad >= 0")]))

add(P, T("sch_escenario", "tt_aju_ajuste_curva", "aju", "Ajustes del simulador, en orden. Reaplicarlos sobre la cantidad original reproduce la curva.", [
    U("aju_ui_id_ajuste_curva", "Identificador del ajuste (UUID v7)."),
    U("aju_ui_id_escenario", "Escenario ajustado."),
    ("aju_i_orden", "INTEGER", "NOT NULL", "Orden de aplicación."),
    V("aju_v_tipo", 20, "Tipo (DESPLAZAMIENTO, ESCALA, PUNTO, RESTABLECER).", None),
    ("aju_js_filtro", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Filtro al que aplica (fundo, sector, variedad)."),
    ("aju_d_semana_inicio", "DATE", "NOT NULL DEFAULT DATE '1900-01-01'", "Semana ajustada (solo PUNTO)."),
    ("aju_de_valor", "NUMERIC(16,4)", "NOT NULL DEFAULT 0", "Días, factor o kg objetivo según el tipo."),
    V("aju_v_comentario", 500, "Motivo del ajuste."),
], "aju_ui_id_ajuste_curva", fks=[("aju_ui_id_escenario", "tt_esc_escenario")], uqs=["aju_ui_id_escenario, aju_i_orden"],
   cks=[("aju_v_tipo", "aju_v_tipo IN ('DESPLAZAMIENTO', 'ESCALA', 'PUNTO', 'RESTABLECER')")]))

add(P, outbox())


def escribir(servicio, schemas, tablas, grupos, extra):
    d = ROOT / "services" / servicio / "src/main/resources/db/migration"
    d.mkdir(parents=True, exist_ok=True)
    for f in d.glob("V1_*.sql"):
        f.unlink()
    s = cabecera("Schemas", f"Schemas por dominio funcional de {servicio}.")
    s += "".join(f"CREATE SCHEMA IF NOT EXISTS {x};\n" for x in schemas)
    s += "".join(f"COMMENT ON SCHEMA {x} IS '{c}';\n" for x, c in schemas.items())
    (d / "V1_001__crear_schemas.sql").write_text(s, encoding="utf-8")
    n = 2
    for nombre, lista in grupos:
        (d / f"V1_{n:03d}__crear_{nombre}.sql").write_text("".join(tablas[t].sql(tablas) for t in lista), encoding="utf-8")
        n += 1
    for nombre, sql in extra:
        (d / f"V1_{n:03d}__{nombre}.sql").write_text(sql, encoding="utf-8")
        n += 1


SEED_M = cabecera("Datos iniciales del maestro", "Cultivos y catálogos NO_APLICA. Usuario de auditoría: responsable técnico del pase.") + """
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
"""

SEED_P = cabecera("Datos iniciales de proyección", "Factores de conversión y plantillas de importación.") + """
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
"""

VISTA_P = cabecera("sch_consulta.uvw_proyeccion_lote", "Proyección semanal por lote con datos del maestro replicado, para curvas y exportación.") + """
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
"""

# Bitácora de cambios del maestro (prefijo ta: auditoría). Va como migración nueva al final
# para no alterar las ya aplicadas (Flyway valida el checksum de cada versión).
BITACORA = T("sch_auditoria", "ta_bit_bitacora", "bit", "Bitácora de cambios del maestro: qué cambió, valor anterior y nuevo, quién, cuándo y desde dónde.", [
    U("bit_ui_id_bitacora", "Identificador del registro de bitácora (UUID v7)."),
    V("bit_v_entidad", 30, "Entidad modificada (LOTE, LOTE_CAMPANIA, FUNDO, VARIEDAD...).", None),
    U("bit_ui_id_registro", "Identificador del registro modificado."),
    V("bit_v_operacion", 20, "Operación (CREAR, MODIFICAR, ELIMINAR).", None),
    V("bit_v_origen", 20, "Origen del cambio (API, CARGA_MASIVA).", None),
    V("bit_v_descripcion", 250, "Descripción legible del registro (ej. Lote CH01 · Challapampa).", None),
    ("bit_js_antes", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Valores antes del cambio."),
    ("bit_js_despues", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Valores después del cambio."),
    ("bit_js_campos", "JSONB", "NOT NULL DEFAULT '[]'::jsonb", "Campos que cambiaron."),
], "bit_ui_id_bitacora",
   cks=[("bit_v_operacion", "bit_v_operacion IN ('CREAR', 'MODIFICAR', 'ELIMINAR')")],
   idx=[("bt", "bit_v_entidad, bit_ui_id_registro", None), ("bt", "bit_dt_fecha_creacion", None), ("bt", "bit_v_usuario_creacion", None)])
SQL_BITACORA = (cabecera("Schema sch_auditoria", "Trazabilidad de cambios del maestro agrícola.")
                + "CREATE SCHEMA IF NOT EXISTS sch_auditoria;\n"
                + "COMMENT ON SCHEMA sch_auditoria IS 'Bitácora de cambios del maestro agrícola.';\n\n"
                + BITACORA.sql({}))

# ------------------------------------------------------------------ V1_008 maestro (27/11/2026)
# Cultivo = unidad de negocio; sistema a nivel de lote; centro de costo, polígonos y códigos anteriores;
# casa genética y color por variedad; código ARA para arándano. Conserva todos los datos existentes.
CASA_GENETICA = T("sch_catalogo", "tm_cge_casa_genetica", "cge", "Casas genéticas (obtentores) de las variedades.", [
    U("cge_ui_id_casa_genetica", "Identificador de la casa genética (UUID v7)."),
    V("cge_v_codigo", 10, "Código corto de la casa genética.", None),
    V("cge_v_nombre", 100, "Nombre de la casa genética.", None),
], "cge_ui_id_casa_genetica", uqs=["cge_v_codigo"])
NO_DEFINIDA = "019ac0a0-0000-7000-8000-000000000031"
SQL_V8 = (cabecera("Modelo v2 del maestro", "Unifica cultivo y unidad de negocio, mueve el sistema al lote, agrega centro de costo, polígonos, casa genética y color.")
          + CASA_GENETICA.sql({}) + f"""
INSERT INTO sch_catalogo.tm_cge_casa_genetica (cge_ui_id_casa_genetica, cge_v_codigo, cge_v_nombre, cge_v_usuario_creacion, cge_v_usuario_modificacion)
VALUES ('{NO_DEFINIDA}', 'ND', 'No definida', 'scn.mvp', 'scn.mvp');

-- 1. Cultivo = unidad de negocio: el fundo pertenece al cultivo -------------------------------------
ALTER TABLE sch_organizacion.tm_fun_fundo ADD COLUMN fun_ui_id_cultivo UUID;
UPDATE sch_organizacion.tm_fun_fundo f
   SET fun_ui_id_cultivo = (SELECT c.cam_ui_id_cultivo FROM sch_campania.tm_cam_campania c
                             WHERE c.cam_ui_id_unidad_negocio = f.fun_ui_id_unidad_negocio
                             ORDER BY c.cam_bo_flg_eliminacion, c.cam_dt_fecha_creacion LIMIT 1);
UPDATE sch_organizacion.tm_fun_fundo
   SET fun_ui_id_cultivo = (SELECT cul_ui_id_cultivo FROM sch_catalogo.tm_cul_cultivo WHERE cul_v_codigo = 'UVA')
 WHERE fun_ui_id_cultivo IS NULL;
ALTER TABLE sch_organizacion.tm_fun_fundo ALTER COLUMN fun_ui_id_cultivo SET NOT NULL;
ALTER TABLE sch_organizacion.tm_fun_fundo ADD CONSTRAINT fk_tm_fun_fundo_tm_cul_cultivo
    FOREIGN KEY (fun_ui_id_cultivo) REFERENCES sch_catalogo.tm_cul_cultivo (cul_ui_id_cultivo);
DROP INDEX sch_organizacion.idx_btu_tm_fun_fundo_01;
ALTER TABLE sch_organizacion.tm_fun_fundo DROP CONSTRAINT fk_tm_fun_fundo_tm_une_unidad_negocio;
ALTER TABLE sch_organizacion.tm_fun_fundo DROP COLUMN fun_ui_id_unidad_negocio;
CREATE UNIQUE INDEX idx_btu_tm_fun_fundo_01 ON sch_organizacion.tm_fun_fundo (fun_ui_id_cultivo, fun_v_codigo)
    WHERE fun_bo_flg_eliminacion = FALSE;
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_ui_id_cultivo IS 'Cultivo (unidad de negocio) al que pertenece el fundo.';

DROP INDEX sch_campania.idx_btu_tm_cam_campania_01;
ALTER TABLE sch_campania.tm_cam_campania DROP CONSTRAINT fk_tm_cam_campania_tm_une_unidad_negocio;
ALTER TABLE sch_campania.tm_cam_campania DROP COLUMN cam_ui_id_unidad_negocio;
CREATE UNIQUE INDEX idx_btu_tm_cam_campania_01 ON sch_campania.tm_cam_campania (cam_ui_id_cultivo, cam_v_codigo)
    WHERE cam_bo_flg_eliminacion = FALSE;

DROP TABLE sch_organizacion.tm_une_unidad_negocio;

-- 2. Sistema de cultivo a nivel de lote ------------------------------------------------------------
ALTER TABLE sch_organizacion.tm_lot_lote ADD COLUMN lot_ui_id_sistema UUID;
UPDATE sch_organizacion.tm_lot_lote l
   SET lot_ui_id_sistema = (SELECT lca.lca_ui_id_sistema FROM sch_campania.tm_lca_lote_campania lca
                             WHERE lca.lca_ui_id_lote = l.lot_ui_id_lote
                             ORDER BY lca.lca_bo_flg_eliminacion, lca.lca_dt_fecha_modificacion DESC LIMIT 1);
UPDATE sch_organizacion.tm_lot_lote l
   SET lot_ui_id_sistema = (SELECT s.sis_ui_id_sistema FROM sch_catalogo.tm_sis_sistema s
                              JOIN sch_organizacion.tm_fun_fundo f ON f.fun_ui_id_cultivo = s.sis_ui_id_cultivo
                             WHERE f.fun_ui_id_fundo = l.lot_ui_id_fundo AND s.sis_v_codigo = 'NO_APLICA' LIMIT 1)
 WHERE lot_ui_id_sistema IS NULL;
ALTER TABLE sch_organizacion.tm_lot_lote ALTER COLUMN lot_ui_id_sistema SET NOT NULL;
ALTER TABLE sch_organizacion.tm_lot_lote ADD CONSTRAINT fk_tm_lot_lote_tm_sis_sistema
    FOREIGN KEY (lot_ui_id_sistema) REFERENCES sch_catalogo.tm_sis_sistema (sis_ui_id_sistema);
ALTER TABLE sch_campania.tm_lca_lote_campania DROP CONSTRAINT fk_tm_lca_lote_campania_tm_sis_sistema;
ALTER TABLE sch_campania.tm_lca_lote_campania DROP COLUMN lca_ui_id_sistema;
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_ui_id_sistema IS 'Sistema de cultivo o conducción del lote (NO_APLICA si no se define).';

-- 3. Lote: centro de costo, polígono y códigos anteriores ------------------------------------------
ALTER TABLE sch_organizacion.tm_lot_lote
    ADD COLUMN lot_v_centro_costo VARCHAR(30) NOT NULL DEFAULT '',
    ADD COLUMN lot_js_poligono JSONB NOT NULL DEFAULT '{{}}'::jsonb,
    ADD COLUMN lot_de_area_poligono_ha NUMERIC(12,4) NOT NULL DEFAULT 0,
    ADD COLUMN lot_v_poligono_archivo VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN lot_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_centro_costo IS 'Centro de costo contable del lote.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_js_poligono IS 'Polígono del lote en GeoJSON (WGS84), obtenido del KMZ/KML/GeoJSON subido.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_de_area_poligono_ha IS 'Área geodésica del polígono en hectáreas.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_v_poligono_archivo IS 'Nombre del archivo del que se tomó el polígono.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_js_codigos_anteriores IS 'Códigos que tuvo el lote; la importación de Excel los reconoce.';
COMMENT ON COLUMN sch_organizacion.tm_lot_lote.lot_de_area_ha IS 'Hectáreas totales del lote.';
COMMENT ON COLUMN sch_campania.tm_lca_lote_campania.lca_de_area_productiva_ha IS 'Hectáreas productivas del lote en la campaña.';

-- 4. Fundo: polígono ---------------------------------------------------------------------------------
ALTER TABLE sch_organizacion.tm_fun_fundo
    ADD COLUMN fun_js_poligono JSONB NOT NULL DEFAULT '{{}}'::jsonb,
    ADD COLUMN fun_de_area_poligono_ha NUMERIC(12,4) NOT NULL DEFAULT 0,
    ADD COLUMN fun_v_poligono_archivo VARCHAR(255) NOT NULL DEFAULT '';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_js_poligono IS 'Polígono del fundo en GeoJSON (WGS84).';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_de_area_poligono_ha IS 'Área geodésica del polígono en hectáreas.';
COMMENT ON COLUMN sch_organizacion.tm_fun_fundo.fun_v_poligono_archivo IS 'Nombre del archivo del que se tomó el polígono.';

-- 5. Variedad: color y casa genética -------------------------------------------------------------------
ALTER TABLE sch_catalogo.tm_var_variedad
    ADD COLUMN var_v_color VARCHAR(7) NOT NULL DEFAULT '',
    ADD COLUMN var_ui_id_casa_genetica UUID NOT NULL DEFAULT '{NO_DEFINIDA}';
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT fk_tm_var_variedad_tm_cge_casa_genetica
    FOREIGN KEY (var_ui_id_casa_genetica) REFERENCES sch_catalogo.tm_cge_casa_genetica (cge_ui_id_casa_genetica);
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT ck_tm_var_variedad_var_v_color
    CHECK (var_v_color = '' OR var_v_color ~ '^#[0-9A-Fa-f]{{6}}$');
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_color IS 'Color de la variedad en hexadecimal (#RRGGBB) para gráficos y mapas.';
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_ui_id_casa_genetica IS 'Casa genética (obtentor) de la variedad.';

-- 6. Código corto del cultivo arándano (clave de integración; proyecciones aplica lo mismo) ---------------
INSERT INTO sch_auditoria.ta_bit_bitacora
    (bit_ui_id_bitacora, bit_v_entidad, bit_ui_id_registro, bit_v_operacion, bit_v_origen, bit_v_descripcion,
     bit_js_antes, bit_js_despues, bit_js_campos, bit_v_usuario_creacion, bit_v_usuario_modificacion)
SELECT '019ac0a0-0000-7000-8000-000000000041', 'CULTIVO', cul_ui_id_cultivo, 'MODIFICAR', 'SCRIPT', 'Cultivo ' || cul_v_nombre,
       '{{"codigo": "ARANDANO"}}'::jsonb, '{{"codigo": "ARA"}}'::jsonb, '["codigo"]'::jsonb, 'scn.mvp', 'scn.mvp'
  FROM sch_catalogo.tm_cul_cultivo WHERE cul_v_codigo = 'ARANDANO';
UPDATE sch_catalogo.tm_cul_cultivo SET cul_v_codigo = 'ARA', cul_v_usuario_modificacion = 'scn.mvp',
       cul_dt_fecha_modificacion = CURRENT_TIMESTAMP
 WHERE cul_v_codigo = 'ARANDANO';
COMMENT ON COLUMN sch_catalogo.tm_cul_cultivo.cul_v_codigo IS 'Código corto del cultivo (UVA, ARA). También identifica a la unidad de negocio.';
""")

SQL_P10 = cabecera("Regularización proyecciones v2", "Código ARA para arándano y códigos anteriores de lote en la réplica.") + """
UPDATE sch_replica.tm_rcp_campania SET rcp_v_cultivo_codigo = 'ARA', rcp_v_usuario_modificacion = 'scn.mvp' WHERE rcp_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_replica.tm_rva_variedad SET rva_v_cultivo_codigo = 'ARA', rva_v_usuario_modificacion = 'scn.mvp' WHERE rva_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_regla.tm_fco_factor_conversion SET fco_v_cultivo_codigo = 'ARA', fco_v_usuario_modificacion = 'scn.mvp' WHERE fco_v_cultivo_codigo = 'ARANDANO';
UPDATE sch_importacion.tm_pla_plantilla_importacion SET pla_v_cultivo_codigo = 'ARA', pla_v_usuario_modificacion = 'scn.mvp' WHERE pla_v_cultivo_codigo = 'ARANDANO';

ALTER TABLE sch_replica.tm_rlc_lote_campania ADD COLUMN rlc_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_js_codigos_anteriores IS 'Códigos anteriores del lote; la importación los reconoce.';
"""

# ------------------------------------------------------------------ V1_011 proyecciones (27/11/2026)
# Capa de factores del escenario (clima, ENOS, huelgas, poda por lote, sanidad...) y registro de consultas a la IA.
NIL = "'00000000-0000-0000-0000-000000000000'"
TIPOS_FACTOR = "'CLIMA', 'ENOS', 'HUELGA', 'PODA', 'SANIDAD', 'MANO_OBRA', 'LOGISTICA', 'HIDRICO', 'OTRO'"
add(P, T("sch_escenario", "tt_fes_factor_escenario", "fes", "Factores externos que ajustan la curva del escenario después de los ajustes manuales.", [
    U("fes_ui_id_factor_escenario", "Identificador del factor (UUID v7)."),
    U("fes_ui_id_escenario", "Escenario al que aplica."),
    ("fes_i_orden", "INTEGER", "NOT NULL", "Orden de aplicación."),
    V("fes_v_tipo", 20, "Tipo (CLIMA, ENOS, HUELGA, PODA, SANIDAD, MANO_OBRA, LOGISTICA, HIDRICO, OTRO).", None),
    V("fes_v_subtipo", 30, "Subtipo dentro del tipo (OLA_CALOR, NINO_COSTERO, PARO_AGRARIO...)."),
    V("fes_v_intensidad", 20, "Intensidad de referencia usada para los valores de partida."),
    V("fes_v_nombre", 150, "Nombre corto del factor.", None),
    V("fes_v_descripcion", 1000, "Descripción o justificación."),
    ("fes_js_alcance", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Lotes a los que aplica (fundo, sector, variedad, anio)."),
    ("fes_d_fecha_desde", "DATE", "NOT NULL DEFAULT DATE '1900-01-01'", "Inicio de la ventana del efecto (1900-01-01 = toda la campaña)."),
    ("fes_d_fecha_hasta", "DATE", "NOT NULL DEFAULT DATE '1900-01-01'", "Fin de la ventana del efecto (1900-01-01 = toda la campaña)."),
    ("fes_de_probabilidad", "NUMERIC(5,2)", "NOT NULL DEFAULT 100", "Probabilidad de ocurrencia en %; el efecto se pondera por ella."),
    ("fes_js_parametros", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Efecto: volumenPct, dias, capacidadPct, recuperaPct, semanasRecuperacion y días por lote."),
    V("fes_v_origen", 10, "Origen (MANUAL, IA).", "'MANUAL'"),
    U("fes_ui_id_sugerencia_ia", "Sugerencia de IA de la que salió (UUID nulo si es manual)."),
    V("fes_v_fuente", 300, "Fuente de la información (comunicado ENFEN, SENAMHI, noticia...)."),
    ("fes_bo_flg_activo", "BOOLEAN", "NOT NULL DEFAULT TRUE", "Si el factor se aplica a la curva."),
], "fes_ui_id_factor_escenario", fks=[("fes_ui_id_escenario", "tt_esc_escenario")], uqs=["fes_ui_id_escenario, fes_i_orden"],
   cks=[("fes_v_tipo", f"fes_v_tipo IN ({TIPOS_FACTOR})"), ("fes_v_origen", "fes_v_origen IN ('MANUAL', 'IA')"),
        ("fes_de_probabilidad", "fes_de_probabilidad BETWEEN 0 AND 100")]))
P["tt_fes_factor_escenario"].cols[14] = ("fes_ui_id_sugerencia_ia", "UUID", f"NOT NULL DEFAULT {NIL}", "Sugerencia de IA de la que salió (UUID nulo si es manual).")
add(P, T("sch_escenario", "ta_sia_sugerencia_ia", "sia", "Consultas al asistente de IA sobre un escenario y lo que respondió (trazabilidad).", [
    U("sia_ui_id_sugerencia_ia", "Identificador de la consulta (UUID v7)."),
    U("sia_ui_id_escenario", "Escenario consultado."),
    V("sia_v_consulta", 4000, "Lo que escribió el usuario."),
    ("sia_bo_flg_busqueda_web", "BOOLEAN", "NOT NULL DEFAULT FALSE", "Si se permitió buscar información actual en la web."),
    V("sia_v_modelo", 50, "Modelo de IA usado.", None),
    ("sia_js_respuesta", "JSONB", "NOT NULL DEFAULT '{}'::jsonb", "Propuesta devuelta por la IA."),
    ("sia_i_tokens_entrada", "INTEGER", "NOT NULL DEFAULT 0", "Tokens de entrada consumidos."),
    ("sia_i_tokens_salida", "INTEGER", "NOT NULL DEFAULT 0", "Tokens de salida consumidos."),
    V("sia_v_estado", 15, "Resultado (OK, ERROR, RECHAZADA).", None),
    V("sia_v_error", 1000, "Detalle del error, si lo hubo."),
], "sia_ui_id_sugerencia_ia", fks=[("sia_ui_id_escenario", "tt_esc_escenario")],
   cks=[("sia_v_estado", "sia_v_estado IN ('OK', 'ERROR', 'RECHAZADA')")],
   idx=[("bt", "sia_ui_id_escenario, sia_dt_fecha_creacion", None)]))
SQL_P11 = P["tt_fes_factor_escenario"].sql(P) + P["ta_sia_sugerencia_ia"].sql(P)

# ------------------------------------------------------------------ V1_012 proyecciones (28/11/2026)
# La consulta al asistente de IA deja de tener tope de 4000 caracteres.
SQL_P12 = cabecera("Consulta de IA sin límite", "La consulta del planner al asistente de IA admite texto de cualquier largo.") + """
ALTER TABLE sch_escenario.ta_sia_sugerencia_ia ALTER COLUMN sia_v_consulta TYPE TEXT;
COMMENT ON COLUMN sch_escenario.ta_sia_sugerencia_ia.sia_v_consulta IS 'Lo que escribió el usuario (sin límite de largo).';
"""

# ------------------------------------------------------------------ V1_009 maestro (27/11/2026)
# El color de la variedad pasa a ser una lista cerrada: ROJA, VERDE, NEGRA o '' ("-").
SQL_V9 = cabecera("sch_catalogo.tm_var_variedad", "Color de la variedad como lista: ROJA, VERDE, NEGRA o vacío.") + """
ALTER TABLE sch_catalogo.tm_var_variedad DROP CONSTRAINT ck_tm_var_variedad_var_v_color;
UPDATE sch_catalogo.tm_var_variedad SET var_v_color = '', var_v_usuario_modificacion = 'scn.mvp',
       var_dt_fecha_modificacion = CURRENT_TIMESTAMP
 WHERE var_v_color NOT IN ('', 'ROJA', 'VERDE', 'NEGRA');
ALTER TABLE sch_catalogo.tm_var_variedad ALTER COLUMN var_v_color TYPE VARCHAR(10);
ALTER TABLE sch_catalogo.tm_var_variedad ADD CONSTRAINT ck_tm_var_variedad_var_v_color
    CHECK (var_v_color IN ('', 'ROJA', 'VERDE', 'NEGRA'));
COMMENT ON COLUMN sch_catalogo.tm_var_variedad.var_v_color IS 'Color de la variedad: ROJA, VERDE, NEGRA o vacío (sin color).';
"""

escribir("maestro-service",
         {"sch_catalogo": "Catálogos: cultivos, variedades, alias, portainjertos y sistemas.",
          "sch_organizacion": "Estructura física: unidades de negocio, fundos, sectores y lotes.",
          "sch_campania": "Campañas y configuración de lotes por campaña.",
          "sch_integracion": "Outbox de eventos hacia Kafka."},
         M,
         [("sch_catalogo", ["tm_cul_cultivo", "tm_var_variedad", "tm_ali_alias", "tm_por_portainjerto", "tm_sis_sistema"]),
          ("sch_organizacion", ["tm_une_unidad_negocio", "tm_fun_fundo", "tm_sec_sector", "tm_lot_lote"]),
          ("sch_campania", ["tm_cam_campania", "tm_lca_lote_campania"]),
          ("sch_integracion", ["tt_out_evento_salida"])],
         [("datos_iniciales", SEED_M), ("crear_sch_auditoria", SQL_BITACORA), ("modelo_v2_cultivo_lote_variedad", SQL_V8), ("color_variedad_lista", SQL_V9)])

escribir("proyecciones-service",
         {"sch_replica": "Copia de solo lectura del maestro agrícola, alimentada por Kafka.",
          "sch_regla": "Reglas de transformación: factores de conversión.",
          "sch_importacion": "Plantillas, archivos, importaciones y staging.",
          "sch_escenario": "Escenarios, eventos, proyección semanal y ajustes.",
          "sch_integracion": "Outbox de eventos hacia Kafka."},
         P,
         [("sch_replica", ["tm_rcp_campania", "tm_rva_variedad", "tm_rlc_lote_campania"]),
          ("sch_regla", ["tm_fco_factor_conversion"]),
          ("sch_escenario_base", ["tt_esc_escenario", "ta_ees_escenario_estado"]),
          ("sch_importacion", ["tm_pla_plantilla_importacion", "tt_arc_archivo", "tt_imp_importacion", "tx_ifi_importacion_fila"]),
          ("sch_escenario_detalle", ["tt_efe_evento_fenologico", "tt_pse_proyeccion_semanal", "tt_aju_ajuste_curva"]),
          ("sch_integracion", ["tt_out_evento_salida"])],
         [("datos_iniciales", SEED_P), ("crear_vistas_consulta", VISTA_P), ("regularizar_cultivo_ara_codigos_lote", SQL_P10), ("crear_factores_escenario", SQL_P11), ("ampliar_consulta_ia", SQL_P12)])
print("migraciones generadas")


# ================================================================== mano-obra-service (27/11/2026)
# Módulo de proyección de mano de obra. Catálogo propio de áreas y labores; fundos, lotes y campañas
# se reciben del maestro agrícola por Kafka (réplica de solo lectura, igual que proyecciones).
MO = {}
add(MO, T("sch_catalogo", "tm_are_area_labor", "are", "Áreas donde se ejecutan las labores (Campo, Packing).", [
    U("are_ui_id_area_labor", "Identificador del área (UUID v7)."),
    V("are_v_codigo", 10, "Código corto del área (CAM, PAC).", None),
    V("are_v_nombre", 100, "Nombre del área.", None),
    ("are_bo_flg_usa_lote", "BOOLEAN", "NOT NULL DEFAULT TRUE", "Indica si las labores del área se asignan a un lote (Campo sí, Packing no)."),
], "are_ui_id_area_labor", uqs=["are_v_codigo"]))
add(MO, T("sch_catalogo", "tm_lab_labor", "lab", "Labores de campo y packing que se proyectan en mano de obra.", [
    U("lab_ui_id_labor", "Identificador de la labor (UUID v7)."),
    U("lab_ui_id_area_labor", "Área de la labor."),
    V("lab_v_codigo", 10, "Código corto de la labor (POD, COS, EMB...).", None),
    V("lab_v_nombre", 100, "Nombre de la labor.", None),
    V("lab_v_unidad_rendimiento", 30, "Unidad en que se mide el avance de la labor (plantas, kg, cajas...)."),
    V("lab_v_descripcion", 250, "Descripción de la labor."),
], "lab_ui_id_labor", fks=[("lab_ui_id_area_labor", "tm_are_area_labor")], uqs=["lab_v_codigo"], idx=[("bt", "lab_ui_id_area_labor", None)]))
for nombre in ["tm_rcp_campania", "tm_rlc_lote_campania"]:
    MO[nombre] = P[nombre]
MO["ta_bit_bitacora"] = BITACORA

SEED_MO = cabecera("Datos iniciales de mano de obra", "Áreas y labores iniciales.") + """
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
"""

SQL_RLC_ANT = cabecera("sch_replica.tm_rlc_lote_campania", "Códigos anteriores del lote en la réplica.") + """
ALTER TABLE sch_replica.tm_rlc_lote_campania ADD COLUMN rlc_js_codigos_anteriores JSONB NOT NULL DEFAULT '[]'::jsonb;
COMMENT ON COLUMN sch_replica.tm_rlc_lote_campania.rlc_js_codigos_anteriores IS 'Códigos anteriores del lote.';
"""

# V1_007 (27/11/2026): proyecciones de mano de obra cargadas desde Excel (jornales por labor, lote y semana).
MO_P = {}
MO_P["tm_rcp_campania"] = P["tm_rcp_campania"]
MO_P["tm_lab_labor"] = MO["tm_lab_labor"]
add(MO_P, T("sch_proyeccion", "tt_pmo_proyeccion_mano_obra", "pmo", "Proyecciones de mano de obra por campaña, versionadas por tipo y fecha de corte.", [
    U("pmo_ui_id_proyeccion_mano_obra", "Identificador de la proyección (UUID v7)."),
    U("pmo_ui_id_campania", "Campaña del maestro agrícola (réplica)."),
    V("pmo_v_tipo", 20, "Tipo de proyección (FORECAST, PRESUPUESTO).", None),
    ("pmo_d_fecha_corte", "DATE", "NOT NULL", "Fecha de corte de la proyección."),
    ("pmo_i_version", "INTEGER", "NOT NULL DEFAULT 1", "Versión dentro de la campaña, tipo y fecha de corte."),
    V("pmo_v_nombre", 100, "Nombre estándar (FC 2026-11 v1).", None),
    V("pmo_v_nombre_origen", 150, "Nombre con que el usuario identifica la proyección en su Excel."),
    V("pmo_v_estado", 20, "Estado (BORRADOR, PUBLICADO, ARCHIVADO).", "'BORRADOR'"),
    V("pmo_v_unidad", 20, "Unidad de la cantidad (JORNALES, PERSONAS).", "'JORNALES'"),
    V("pmo_v_archivo_nombre", 255, "Nombre del archivo Excel cargado."),
    V("pmo_v_hoja", 100, "Hoja del Excel que se importó."),
    V("pmo_v_comentario", 500, "Comentario del último cambio de estado."),
], "pmo_ui_id_proyeccion_mano_obra", fks=[("pmo_ui_id_campania", "tm_rcp_campania")],
   uqs=["pmo_ui_id_campania, pmo_v_tipo, pmo_d_fecha_corte, pmo_i_version"],
   cks=[("pmo_v_tipo", "pmo_v_tipo IN ('FORECAST', 'PRESUPUESTO')"),
        ("pmo_v_estado", "pmo_v_estado IN ('BORRADOR', 'PUBLICADO', 'ARCHIVADO')"),
        ("pmo_v_unidad", "pmo_v_unidad IN ('JORNALES', 'PERSONAS')")]))
add(MO_P, T("sch_proyeccion", "tt_dmo_detalle_mano_obra", "dmo", "Cantidad semanal de mano de obra por labor y lote (o por labor y fundo en packing).", [
    U("dmo_ui_id_detalle_mano_obra", "Identificador del detalle (UUID v7)."),
    U("dmo_ui_id_proyeccion_mano_obra", "Proyección a la que pertenece."),
    U("dmo_ui_id_labor", "Labor proyectada."),
    ("dmo_ui_id_lote_campania", "UUID", "NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000'", "Lote de la campaña; UUID nulo para labores que no se asignan a lote (packing)."),
    V("dmo_v_fundo_codigo", 10, "Código del fundo (opcional en packing)."),
    ("dmo_d_semana_inicio", "DATE", "NOT NULL", "Lunes de la semana."),
    ("dmo_de_cantidad", "NUMERIC(14,4)", "NOT NULL DEFAULT 0", "Jornales o personas de la semana."),
    ("dmo_i_fila_excel", "INTEGER", "NOT NULL DEFAULT 0", "Fila del Excel de origen."),
], "dmo_ui_id_detalle_mano_obra",
   fks=[("dmo_ui_id_proyeccion_mano_obra", "tt_pmo_proyeccion_mano_obra"), ("dmo_ui_id_labor", "tm_lab_labor")],
   uqs=["dmo_ui_id_proyeccion_mano_obra, dmo_ui_id_labor, dmo_ui_id_lote_campania, dmo_v_fundo_codigo, dmo_d_semana_inicio"],
   cks=[("dmo_de_cantidad", "dmo_de_cantidad >= 0")],
   idx=[("bt", "dmo_ui_id_proyeccion_mano_obra", None)]))
SQL_MO7 = (cabecera("Schema sch_proyeccion", "Proyecciones de mano de obra cargadas desde Excel.")
           + "CREATE SCHEMA IF NOT EXISTS sch_proyeccion;\n"
           + "COMMENT ON SCHEMA sch_proyeccion IS 'Proyecciones de mano de obra: cabecera versionada y detalle semanal por labor y lote.';\n\n"
           + MO_P["tt_pmo_proyeccion_mano_obra"].sql(MO_P) + MO_P["tt_dmo_detalle_mano_obra"].sql(MO_P))

escribir("mano-obra-service",
         {"sch_catalogo": "Catálogos de mano de obra: áreas y labores.",
          "sch_replica": "Copia de solo lectura del maestro agrícola (campañas, fundos, lotes), alimentada por Kafka.",
          "sch_auditoria": "Bitácora de cambios de los catálogos de mano de obra."},
         MO,
         [("sch_catalogo", ["tm_are_area_labor", "tm_lab_labor"]),
          ("sch_replica", ["tm_rcp_campania", "tm_rlc_lote_campania"]),
          ("sch_auditoria", ["ta_bit_bitacora"])],
         [("datos_iniciales", SEED_MO), ("replica_codigos_anteriores", SQL_RLC_ANT), ("crear_sch_proyeccion", SQL_MO7)])
print("migraciones mano de obra generadas")

