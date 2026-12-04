"""Genera los Excel de carga masiva del maestro a partir de los forecasts actuales.

Uso:  python3 tools/generar_maestros_ejemplo.py   (requiere openpyxl)
Salida: samples/maestro_goa_uva_2026-27.xlsx y samples/maestro_piscu_arandano_2026-27.xlsx

- Uva: lotes, fundos, variedad, portainjerto, estado y año productivo de la hoja FC OCT (la más reciente).
  Los alias salen de comparar la variedad de cada lote entre BD, FC AUG y FC OCT (mismo lote, nombre distinto).
- Arándano: lotes, equipo (sector), variedad y área de la hoja "kgs Brutos".
"""
import re
import unicodedata
from pathlib import Path

import openpyxl

ROOT = Path(__file__).resolve().parent.parent
GOA = ROOT / "GOA - Proyeccion Cajas de Exportacion (8.2 Kgs.) - Campaña 26.27 (26.11.05) - Forecast Octubre.xlsx"
PISCU = ROOT / "11. Curva Producción Noviembre 2026.xlsx"
COLS = ["cultivo", "campania", "campania_inicio", "campania_fin", "fundo_codigo", "fundo_nombre", "sector_codigo",
        "sector_nombre", "lote", "codigos_anteriores", "centro_costo", "ha_totales", "ha_productivas", "sistema", "variedad",
        "portainjerto", "anio_productivo", "estado_productivo", "plantas_totales"]
# Códigos cortos acordados (27/11/2026): fundo 2 caracteres, variedad 3, cultivo UVA / ARA.
FUNDOS = {"Challapampa": "CH", "Milagritos": "ML", "Los Laureles": "LL", "El Arenal": "EA", "Las Casuarinas": "LC",
          "La Esperanza I": "L1", "La Esperanza II": "L2", "Piscu": "PI"}
VARIEDADES = {"Adora": "ADO", "Allison": "ALL", "Autumn Crisp": "ACR", "Flavor Crush": "FCR", "Ivory": "IVO",
              "Jack's Salute": "JSA", "Ruby Rush (Sugra53)": "R53", "Ruby Rush (Sugra57)": "R57", "Sweet Celebration": "SCE",
              "Sweet Favors": "SFA", "Sweet Globe": "SGL", "Apex (FCM14-057)": "APX", "Mega Crisp": "MCR", "Mega Early": "MEA",
              "Mega Gem": "MGE"}


def codigo(s):
    s = unicodedata.normalize("NFD", s.strip())
    s = "".join(c for c in s if unicodedata.category(c) != "Mn").upper()
    return re.sub(r"[^A-Z0-9]+", "_", s).strip("_")[:30]


def escribir(destino, filas, alias, cultivo):
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "lotes"
    ws.append(COLS)
    for f in filas:
        ws.append([f.get(c, "") for c in COLS])
    wv = wb.create_sheet("variedades")
    wv.append(["cultivo", "codigo", "nombre", "color", "casa_genetica"])
    for v in sorted({f["variedad"] for f in filas}):
        wv.append([cultivo, VARIEDADES.get(v, ""), v, "", ""])
    wa = wb.create_sheet("alias_variedad")
    wa.append(["cultivo", "variedad", "alias"])
    for a in alias:
        wa.append(list(a))
    destino.parent.mkdir(exist_ok=True)
    wb.save(destino)
    print(f"{destino.name}: {len(filas)} lotes, {len(alias)} alias")


def uva():
    wb = openpyxl.load_workbook(GOA, data_only=True, read_only=True)
    filas = []
    for r in wb["FC OCT"].iter_rows(min_row=8, max_col=26, values_only=True):
        if not r[3]:
            continue
        if not r[6]:
            continue  # lotes con área 0 en el Excel (sin plantar): no entran al maestro
        filas.append({"cultivo": "UVA", "campania": "2627", "campania_inicio": "2026-04-01", "campania_fin": "2027-03-31",
                      "fundo_codigo": FUNDOS.get(r[2].strip(), ""), "fundo_nombre": r[2].strip(), "lote": r[3].strip(),
                      "ha_totales": r[6], "ha_productivas": r[6], "variedad": r[4].strip(),
                      "portainjerto": (r[5] or "").strip(), "anio_productivo": r[10] or 0, "estado_productivo": r[9] or "",
                      "plantas_totales": int(r[19] or 0)})
    # alias: mismo lote con otro nombre de variedad en versiones anteriores
    actual = {(f["fundo_nombre"], f["lote"]): f["variedad"] for f in filas}
    alias = set()
    for sn in ["BD", "FC AUG"]:
        for r in wb[sn].iter_rows(min_row=8, max_col=6, values_only=True):
            if r[3] and (r[2].strip(), r[3].strip()) in actual:
                antes, ahora = r[4].strip(), actual[(r[2].strip(), r[3].strip())]
                if antes != ahora:
                    alias.add(("UVA", ahora, antes))
    escribir(ROOT / "samples/maestro_uva_2627.xlsx", filas, sorted(alias), "UVA")


def arandano():
    wb = openpyxl.load_workbook(PISCU, data_only=True, read_only=True)
    filas = []
    for r in wb["kgs Brutos"].iter_rows(min_row=4, max_row=200, max_col=6, values_only=True):
        if not r[2] or not r[3]:
            continue
        eq = str(r[1]).strip()
        viejo = str(r[2]).strip()
        filas.append({"cultivo": "ARA", "campania": "2627", "campania_inicio": "2026-04-01", "campania_fin": "2027-03-31",
                      "fundo_codigo": "PI", "fundo_nombre": "Piscu", "sector_codigo": eq, "sector_nombre": "Equipo " + eq[1:],
                      "lote": "PI" + viejo[1:], "codigos_anteriores": viejo, "ha_totales": r[4], "ha_productivas": r[4],
                      "variedad": str(r[3]).strip()})
    alias = [("ARA", "Apex (FCM14-057)", "FCM14-057"), ("ARA", "Apex (FCM14-057)", "FCM 14-057"),
             ("ARA", "Apex (FCM14-057)", "Apex")]
    escribir(ROOT / "samples/maestro_arandano_2627.xlsx", filas, alias, "ARA")


if __name__ == "__main__":
    uva()
    arandano()
