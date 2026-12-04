import { useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { del, get, post, M } from '../lib/api'
import { num } from '../lib/formato'
import { MensajeError } from './ui'

type Anillos = number[][][]
interface MultiPoligono { type?: string; coordinates?: Anillos[] }
interface VistaLote { codigo: string; poligono: MultiPoligono; areaHa: number; archivo: string; fundo: string; poligonoFundo: MultiPoligono }
interface VistaFundo { nombre: string; poligono: MultiPoligono; areaHa: number; archivo: string; lotes: { codigo: string; poligono: MultiPoligono; areaHa: number }[] }

/** Proyección equirectangular local (lon escalada por cos(lat)); suficiente para dibujar un fundo. */
function encuadre(geoms: MultiPoligono[], ancho: number, alto: number) {
  const pts = geoms.flatMap((g) => (g.coordinates ?? []).flat(2) as unknown as number[][])
  if (!pts.length) return null
  const lat0 = pts.reduce((a, p) => a + p[1], 0) / pts.length
  const k = Math.cos((lat0 * Math.PI) / 180)
  const xs = pts.map((p) => p[0] * k), ys = pts.map((p) => p[1])
  const [x0, x1, y0, y1] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)]
  const esc = Math.min((ancho - 24) / (x1 - x0 || 1e-9), (alto - 24) / (y1 - y0 || 1e-9))
  const dx = (ancho - (x1 - x0) * esc) / 2, dy = (alto - (y1 - y0) * esc) / 2
  const xy = (p: number[]) => [dx + (p[0] * k - x0) * esc, alto - dy - (p[1] - y0) * esc]
  const ruta = (g: MultiPoligono) => (g.coordinates ?? []).map((pol) => pol.map((r) => r.map((p, i) => `${i ? 'L' : 'M'}${xy(p).map((v) => v.toFixed(1)).join(',')}`).join('') + 'Z').join('')).join('')
  const centro = (g: MultiPoligono) => {
    const r = g.coordinates?.[0]?.[0] ?? []
    const c = r.reduce((a, p) => [a[0] + p[0], a[1] + p[1]], [0, 0]).map((v) => v / (r.length || 1))
    return xy(c)
  }
  return { ruta, centro }
}

/** Polígono del lote o fundo: vista, carga de KMZ/KML/GeoJSON y eliminación. */
export default function Poligono({ tipo, id, titulo, areaDeclaradaHa, editable, onCerrar }: {
  tipo: 'lotes' | 'fundos'; id: string; titulo: string; areaDeclaradaHa?: number; editable: boolean; onCerrar: () => void
}) {
  const qc = useQueryClient()
  const [err, setErr] = useState<unknown>(null)
  const [subiendo, setSubiendo] = useState(false)
  const archivo = useRef<HTMLInputElement>(null)
  const q = useQuery({ queryKey: ['m-poligono', tipo, id], queryFn: () => get<VistaLote & VistaFundo>(`${M}/${tipo}/${id}/poligono`) })
  const refrescar = () => { qc.invalidateQueries({ queryKey: ['m-poligono', tipo, id] }); qc.invalidateQueries({ predicate: (x) => String(x.queryKey[0]).startsWith('m-') }) }
  const subir = async (f: File) => {
    setErr(null); setSubiendo(true)
    try { const fd = new FormData(); fd.append('archivo', f, f.name); await post(`${M}/${tipo}/${id}/poligono`, fd); refrescar() } catch (e) { setErr(e) } finally { setSubiendo(false) }
  }
  const quitar = async () => { setErr(null); try { await del(`${M}/${tipo}/${id}/poligono`); refrescar() } catch (e) { setErr(e) } }
  const d = q.data
  const propio = d?.poligono?.coordinates?.length ? d.poligono : null
  const contexto: MultiPoligono[] = tipo === 'lotes' ? (d?.poligonoFundo?.coordinates?.length ? [d.poligonoFundo] : []) : (d?.lotes ?? []).map((l) => l.poligono)
  const W = 640, H = 360
  const enc = encuadre([...(propio ? [propio] : []), ...contexto], W, H)
  const dif = propio && areaDeclaradaHa ? ((d!.areaHa - areaDeclaradaHa) / areaDeclaradaHa) * 100 : null
  return (
    <div className="tarjeta mb-4 border-marca-200">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-linea px-4 py-2">
        <h2 className="text-sm font-semibold">{titulo}</h2>
        <div className="flex flex-wrap gap-1.5">
          {editable && (
            <>
              <input ref={archivo} type="file" accept=".kmz,.kml,.geojson,.json" className="sr-only" onChange={(e) => { const f = e.target.files?.[0]; if (f) subir(f); e.target.value = '' }} />
              <button className="btn-primario btn-sm" disabled={subiendo} onClick={() => archivo.current?.click()}>{subiendo ? 'Leyendo…' : propio ? 'Reemplazar KMZ/KML' : 'Subir KMZ/KML/GeoJSON'}</button>
              {propio && <button className="btn-peligro btn-sm" onClick={quitar}>Quitar polígono</button>}
            </>
          )}
          <button className="btn btn-sm" onClick={onCerrar}>Cerrar</button>
        </div>
      </div>
      <div className="grid gap-4 p-4 lg:grid-cols-[1fr_260px]">
        <div className="min-w-0 overflow-hidden rounded-lg bg-marca-50">
          {enc ? (
            <svg viewBox={`0 0 ${W} ${H}`} className="mx-auto h-auto max-h-[360px] w-full" role="img" aria-label={`Polígono de ${titulo}`}>
              {tipo === 'lotes' && contexto.map((g, i) => <path key={i} d={enc.ruta(g)} fill="none" stroke="#5f6b77" strokeDasharray="4 3" strokeWidth={1.2} />)}
              {tipo === 'fundos' && propio && <path d={enc.ruta(propio)} fill="#30586a" fillOpacity={0.08} stroke="#30586a" strokeWidth={1.6} />}
              {tipo === 'fundos' && (d?.lotes ?? []).map((l) => {
                const [cx, cy] = enc.centro(l.poligono)
                return <g key={l.codigo}><path d={enc.ruta(l.poligono)} fill="#558ba5" fillOpacity={0.35} stroke="#30586a" strokeWidth={1} /><text x={cx} y={cy} fontSize={10} textAnchor="middle" fill="#2b333c">{l.codigo}</text></g>
              })}
              {tipo === 'lotes' && propio && <path d={enc.ruta(propio)} fill="#558ba5" fillOpacity={0.45} stroke="#30586a" strokeWidth={1.6} />}
            </svg>
          ) : (
            <div className="flex h-[220px] items-center justify-center p-6 text-center text-sm text-tinta-500">
              {q.isLoading ? 'Cargando…' : 'Sin polígono. Sube el KMZ o KML exportado de Google Earth, o un GeoJSON en WGS84.'}
            </div>
          )}
        </div>
        <dl className="space-y-2 text-sm">
          <div><dt className="eyebrow">Área del polígono</dt><dd className="font-titulo text-xl font-semibold">{propio ? `${num(d!.areaHa, 2)} ha` : '—'}</dd></div>
          {areaDeclaradaHa != null && <div><dt className="eyebrow">Ha totales declaradas</dt><dd>{num(areaDeclaradaHa, 2)} ha{dif != null && <span className={Math.abs(dif) > 5 ? ' text-ambar-700' : ' text-tinta-500'}> · {dif > 0 ? '+' : ''}{dif.toFixed(1)}% el polígono</span>}</dd></div>}
          <div><dt className="eyebrow">Archivo</dt><dd className="break-all">{d?.archivo || '—'}</dd></div>
          {tipo === 'fundos' && <div><dt className="eyebrow">Lotes con polígono</dt><dd>{d?.lotes?.length ?? 0}</dd></div>}
          <p className="text-xs text-tinta-500">Se guarda la geometría (GeoJSON) y su área geodésica. Coordenadas WGS84.</p>
        </dl>
      </div>
      <div className="px-4 pb-3"><MensajeError error={err} /></div>
    </div>
  )
}
