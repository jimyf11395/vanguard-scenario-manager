#!/usr/bin/env bash
# Prueba de punta a punta contra el stack local (docker compose up).
# Carga el maestro, importa forecasts reales de uva y arándano, confirma, ajusta, publica y exporta.
set -euo pipefail
cd "$(dirname "$0")/.."
BASE=${BASE:-http://localhost:8090}
GOA="GOA - Proyeccion Cajas de Exportacion (8.2 Kgs.) - Campaña 26.27 (26.11.05) - Forecast Octubre.xlsx"
PISCU="11. Curva Producción Noviembre 2026.xlsx"
OUT=${OUT:-/tmp/scn-e2e}
mkdir -p "$OUT"

token() {
  curl -sf -X POST "$BASE/auth/realms/vanguard/protocol/openid-connect/token" \
    --data-urlencode grant_type=password --data-urlencode client_id=scenario-web \
    --data-urlencode "username=$1" --data-urlencode "password=$2" | python3 -c 'import sys,json;print(json.load(sys.stdin)["access_token"])'
}
j() { python3 -c "import sys,json;d=json.load(sys.stdin);print($1)"; }

ADMIN=$(token admin admin123)
PLANNER=$(token planner planner123)
APROB=$(token aprobador aprobador123)
echo "== tokens OK"

for f in samples/maestro_uva_2627.xlsx samples/maestro_arandano_2627.xlsx; do
  curl -sf -H "Authorization: Bearer $ADMIN" -F "archivo=@$f" "$BASE/api/maestro/cargas-masivas" | j 'd["procesados"], len(d["errores"]), "errores"'
done

echo "== esperando réplica en proyecciones"
for i in $(seq 1 30); do
  N=$(curl -sf -H "Authorization: Bearer $PLANNER" "$BASE/api/proyecciones/campanias" | j 'sum(c["lotes"] for c in d)')
  [ "$N" -ge 212 ] && break
  sleep 2
done
echo "lotes replicados: $N"
CAMPS=$(curl -sf -H "Authorization: Bearer $PLANNER" "$BASE/api/proyecciones/campanias")
UVA=$(echo "$CAMPS" | j '[c["id"] for c in d if c["cultivoCodigo"]=="UVA"][0]')
ARA=$(echo "$CAMPS" | j '[c["id"] for c in d if c["cultivoCodigo"]=="ARA"][0]')

subir() { curl -sf -H "Authorization: Bearer $PLANNER" -F "archivo=@$1;type=application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" "$BASE/api/proyecciones/archivos" | j 'd["archivoId"]'; }
importar() { # archivo plantilla hoja campania tipo corte
  curl -sf -H "Authorization: Bearer $PLANNER" -H 'Content-Type: application/json' "$BASE/api/proyecciones/importaciones" \
    -d "{\"archivoId\":\"$1\",\"plantilla\":\"$2\",\"hoja\":\"$3\",\"campaniaId\":\"$4\",\"tipo\":\"$5\",\"fechaCorte\":\"$6\",\"nombreOrigen\":\"$3\"}"
}
confirmar() { curl -sf -X POST -H "Authorization: Bearer $PLANNER" "$BASE/api/proyecciones/importaciones/$1/confirmar" | j 'd["escenarioId"]'; }

A_GOA=$(subir "$GOA")
A_PIS=$(subir "$PISCU")
uva_imp() { # hoja tipo corte -> id de escenario
  local R
  R=$(importar "$A_GOA" GOA_CAJAS_V1 "$1" "$UVA" "$2" "$3")
  echo "$R" | j '"importación", d["hoja"], "ok", d["filasOk"], "adv", d["filasAdvertencia"], "err", d["filasError"], "kg", round(d["totalKg"])' >&2
  confirmar "$(echo "$R" | j 'd["id"]')"
}
ESC_BD=$(uva_imp "BD" PRESUPUESTO 2026-05-15)
ESC_SEP=$(uva_imp "FC SEP" FORECAST 2026-09-30)
ESC_OCT=$(uva_imp "FC OCT" FORECAST 2026-10-31)
R=$(importar "$A_PIS" PISCU_KG_V1 "kgs Brutos" "$ARA" FORECAST 2026-11-20)
echo "$R" | j '"importación arándano", "ok", d["filasOk"], "adv", d["filasAdvertencia"], "err", d["filasError"], "kg", round(d["totalKg"])'
IMP_ARA=$(echo "$R" | j 'd["id"]')
curl -sf -H "Authorization: Bearer $PLANNER" "$BASE/api/proyecciones/importaciones/$IMP_ARA/filas?severidad=ADVERTENCIA" | j 'd[0]["lote"], d[0]["mensajes"]'
ESC_ARA=$(confirmar "$IMP_ARA")

echo "== totales por escenario (deben cuadrar con la hoja SUMMARY: BD 5,670,356 · FC SEP 5,361,761 · FC OCT 5,375,057 cajas)"
curl -sf -H "Authorization: Bearer $PLANNER" "$BASE/api/proyecciones/escenarios?campania=$UVA" \
  | python3 -c 'import sys,json
for e in json.load(sys.stdin): print("{nombre:<16} {nombreOrigen:<7} {estado:<10}".format(**e), "cajas={:,.0f}".format(e["totalKgExportable"]/8.2))'

OCT=$ESC_OCT
echo "== ajustes sobre FC OCT"
curva() { curl -sf -H "Authorization: Bearer $PLANNER" -H 'Content-Type: application/json' "$BASE/api/proyecciones/escenarios/$OCT/ajustes" -d "$1"; }
curva '{"tipo":"DESPLAZAMIENTO","filtro":{"fundo":"Challapampa"},"valor":7}' | j '"tras desplazar Challapampa +7 días; ajustes:", len(d["ajustes"])'
curva '{"tipo":"ESCALA","filtro":{"variedad":"Sweet Globe"},"valor":1.1}' | j '"tras +10% Sweet Globe; ajustes:", len(d["ajustes"])'
C=$(curva '{"tipo":"PUNTO","filtro":{},"semana":"2026-12-28","valor":4000000}')
echo "$C" | j '"semana 2026-12-28 total ajustado:", round(sum(g["ajustado"][d["semanas"].index("2026-12-28")] for g in d["grupos"]))'
echo "$C" | j '"total original:", round(sum(sum(g["original"]) for g in d["grupos"])), "total ajustado:", round(sum(sum(g["ajustado"]) for g in d["grupos"]))'

echo "== publicar FC OCT como aprobador y verificar que el planner no puede publicar"
curl -s -o /dev/null -w "planner publica -> HTTP %{http_code}\n" -X POST -H "Authorization: Bearer $PLANNER" -H 'Content-Type: application/json' -d '{}' "$BASE/api/proyecciones/escenarios/$OCT/publicar"
curl -sf -X POST -H "Authorization: Bearer $APROB" -H 'Content-Type: application/json' -d '{"comentario":"Prueba e2e"}' "$BASE/api/proyecciones/escenarios/$OCT/publicar" | j '"estado:", d["estado"]'
curl -s -o /dev/null -w "ajuste sobre publicado -> HTTP %{http_code}\n" -H "Authorization: Bearer $PLANNER" -H 'Content-Type: application/json' -d '{"tipo":"ESCALA","filtro":{},"valor":1.2}' "$BASE/api/proyecciones/escenarios/$OCT/ajustes"

curl -sf -H "Authorization: Bearer $PLANNER" -o "$OUT/FC_OCT_ajustado.xlsx" "$BASE/api/proyecciones/escenarios/$OCT/exportar"
curl -sf -H "Authorization: Bearer $PLANNER" -o "$OUT/arandano.xlsx" "$BASE/api/proyecciones/escenarios/$ESC_ARA/exportar"
echo "== exportados en $OUT"; ls -la "$OUT"
