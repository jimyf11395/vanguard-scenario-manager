import { useEffect, useMemo, useState } from 'react'
import type { Grupo } from '../lib/api'
import { aplicar, sumar, type Ajuste, type Filtro } from '../lib/simulador'
import { compacto, fecha, num, semanaIso } from '../lib/formato'
import Curva, { type SerieCurva } from './Curva'
import { Segmentos } from './ui'

type Metrica = 'total' | 'hasta' | 'pico' | 'semana'

interface Props {
  grupos: Grupo[]
  semanas: string[]
  ajustes: Ajuste[]
  filtro: Filtro
  /** kg base -> unidad mostrada (etapa × unidad comercial). */
  factor: number
  unidad: string
  descripcionFiltro: string
  diasActual: number
  escalaActual: number
  editable: boolean
  aplicando: boolean
  onAplicar: (dias: number, escala: number) => void
  colores: { actual: string; seleccion: string; temprano: string; tardio: string }
}

// Divergente: azul de la marca (más) <-> rojo terroso (menos), punto medio neutro. 3 pasos por brazo.
const MAS = ['#dbe9f2', '#9fc4dc', '#558ba5', '#30586a']
const MENOS = ['#f6dcd6', '#eba99c', '#d7594e', '#a33b31']
const NEUTRO = '#eef1f4'

function rango(max: number, paso: number): number[] {
  const out: number[] = []
  for (let x = -max; x <= max + 1e-9; x += paso) out.push(Math.round(x))
  return out
}

/**
 * Análisis de sensibilidad: recalcula la curva del filtro activo para cada combinación de
 * cambio de fecha (días) y cambio de volumen (%), con el mismo algoritmo del simulador.
 * No guarda nada; "Aplicar a la curva" registra la combinación elegida como ajustes.
 */
export default function Sensibilidad(p: Props) {
  const [maxDias, setMaxDias] = useState(14)
  const [pasoDias, setPasoDias] = useState(7)
  const [maxVol, setMaxVol] = useState(20)
  const [pasoVol, setPasoVol] = useState(10)
  const [metrica, setMetrica] = useState<Metrica>('hasta')
  const n = p.semanas.length
  const primeraConVolumen = useMemo(() => {
    const base = sumar(aplicar(p.grupos, p.ajustes), p.filtro, n, false)
    const i = base.findIndex((v) => v > 0.5)
    return i < 0 ? p.semanas[0] : p.semanas[i]
  }, [p.grupos, p.ajustes, p.filtro, n, p.semanas])
  const [corte, setCorte] = useState(() => `${primeraConVolumen.slice(0, 4)}-12-31`)
  const [sel, setSel] = useState<{ d: number; v: number }>({ d: 0, v: 0 })
  // Al aplicar una combinación la curva actual cambia: la selección vuelve a "sin cambio".
  useEffect(() => setSel({ d: 0, v: 0 }), [p.diasActual, p.escalaActual])

  const dias = rango(maxDias, pasoDias)
  const vols = rango(maxVol, pasoVol)

  const curvaDe = useMemo(() => {
    const cache = new Map<string, number[]>()
    return (d: number, v: number) => {
      const k = `${d}|${v}`
      if (!cache.has(k)) {
        const aj: Ajuste[] = [
          ...p.ajustes,
          { tipo: 'DESPLAZAMIENTO', filtro: p.filtro, semana: -1, valor: p.diasActual + d },
          { tipo: 'ESCALA', filtro: p.filtro, semana: -1, valor: p.escalaActual * (1 + v / 100) },
        ]
        cache.set(k, sumar(aplicar(p.grupos, aj), p.filtro, n, false).map((x) => x * p.factor))
      }
      return cache.get(k)!
    }
  }, [p.ajustes, p.filtro, p.diasActual, p.escalaActual, p.grupos, n, p.factor])

  const iCorte = p.semanas.findIndex((s) => s > corte)
  const medir = (c: number[]): number => {
    if (metrica === 'total') return c.reduce((a, b) => a + b, 0)
    if (metrica === 'hasta') return c.slice(0, iCorte < 0 ? c.length : iCorte).reduce((a, b) => a + b, 0)
    if (metrica === 'pico') return Math.max(...c)
    let k = 0
    c.forEach((x, i) => { if (x > c[k]) k = i })
    return k
  }
  const base = medir(curvaDe(0, 0))
  const celdas = dias.map((d) => vols.map((v) => {
    const val = medir(curvaDe(d, v))
    return { d, v, val, delta: val - base, pct: base ? ((val - base) / base) * 100 : 0 }
  }))
  const maxAbs = Math.max(1e-9, ...celdas.flat().map((c) => Math.abs(metrica === 'semana' ? c.delta : c.pct)))
  const color = (c: { delta: number; pct: number }) => {
    const x = metrica === 'semana' ? c.delta : c.pct
    if (Math.abs(x) < (metrica === 'semana' ? 0.5 : 0.05)) return { bg: NEUTRO, fg: '#2b333c' }
    const paso = Math.min(3, Math.floor((Math.abs(x) / maxAbs) * 3.999))
    const bg = (x > 0 ? MAS : MENOS)[paso]
    return { bg, fg: paso >= 2 ? '#ffffff' : '#2b333c' }
  }
  const formatear = (val: number) => metrica === 'semana' ? `S${semanaIso(p.semanas[val])}` : compacto(val)
  const formatearDelta = (c: { delta: number; pct: number }) => {
    if (metrica === 'semana') return c.delta === 0 ? '=' : `${c.delta > 0 ? '+' : ''}${c.delta} sem`
    return Math.abs(c.pct) < 0.05 ? '=' : `${c.pct > 0 ? '+' : ''}${c.pct.toFixed(1)}%`
  }
  const efecto = (d: number, v: number) => {
    const val = medir(curvaDe(d, v))
    return metrica === 'semana' ? `${val - base > 0 ? '+' : ''}${val - base} semanas` : `${val - base >= 0 ? '+' : ''}${num(val - base)} ${p.unidad}`
  }

  // Curvas: actual, selección y extremos de fecha con el volumen elegido.
  const curvas: SerieCurva[] = [
    { id: 'actual', nombre: 'Actual', color: p.colores.actual, valores: curvaDe(0, 0), area: true },
    { id: 'sel', nombre: `Selección (${sel.d > 0 ? '+' : ''}${sel.d} d, ${sel.v > 0 ? '+' : ''}${sel.v}%)`, color: p.colores.seleccion, valores: curvaDe(sel.d, sel.v) },
    { id: 'temprano', nombre: `${-maxDias} días`, color: p.colores.temprano, valores: curvaDe(-maxDias, sel.v) },
    { id: 'tardio', nombre: `+${maxDias} días`, color: p.colores.tardio, valores: curvaDe(maxDias, sel.v) },
  ]
  let lo = n, hi = -1
  curvas.forEach((s) => s.valores.forEach((v, i) => { if ((v ?? 0) > 0.5) { lo = Math.min(lo, i); hi = Math.max(hi, i) } }))
  if (hi < 0) { lo = 0; hi = n - 1 }
  lo = Math.max(0, lo - 1); hi = Math.min(n - 1, hi + 1)
  const recorte = curvas.map((s) => ({ ...s, valores: s.valores.slice(lo, hi + 1) }))
  const sems = p.semanas.slice(lo, hi + 1)
  const esBase = sel.d === 0 && sel.v === 0
  const titMetrica = { total: 'Total de la campaña', hasta: `Volumen hasta el ${fecha(corte)}`, pico: 'Pico semanal (capacidad)', semana: 'Semana pico' }[metrica]

  return (
    <section className="tarjeta p-5" aria-label="Análisis de sensibilidad">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold text-tinta-900">Análisis de sensibilidad</h2>
          <p className="text-sm text-tinta-500">Qué pasa con <b>{titMetrica.toLowerCase()}</b> si la cosecha se adelanta o atrasa y si el volumen sube o baja. Aplica sobre: <b>{p.descripcionFiltro}</b>. No guarda nada hasta que apliques una combinación.</p>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap items-end gap-x-5 gap-y-3">
        <div className="campo"><span>Métrica</span>
          <Segmentos etiqueta="Métrica" valor={metrica} onChange={setMetrica} opciones={[
            { v: 'hasta', t: 'Volumen hasta una fecha' }, { v: 'pico', t: 'Pico semanal' }, { v: 'semana', t: 'Semana pico' }, { v: 'total', t: 'Total' },
          ]} />
        </div>
        {metrica === 'hasta' && (
          <label className="campo"><span>Fecha de corte</span><input type="date" className="input" value={corte} onChange={(e) => setCorte(e.target.value)} /></label>
        )}
        <label className="campo"><span>Fechas ±</span>
          <select className="input" value={maxDias} onChange={(e) => setMaxDias(+e.target.value)}>{[7, 14, 21, 28].map((x) => <option key={x} value={x}>{x} días</option>)}</select>
        </label>
        <label className="campo"><span>Paso</span>
          <select className="input" value={pasoDias} onChange={(e) => setPasoDias(+e.target.value)}>{[3, 7].filter((x) => x <= maxDias).map((x) => <option key={x} value={x}>{x} días</option>)}</select>
        </label>
        <label className="campo"><span>Volumen ±</span>
          <select className="input" value={maxVol} onChange={(e) => setMaxVol(+e.target.value)}>{[10, 20, 30].map((x) => <option key={x} value={x}>{x}%</option>)}</select>
        </label>
        <label className="campo"><span>Paso</span>
          <select className="input" value={pasoVol} onChange={(e) => setPasoVol(+e.target.value)}>{[5, 10].filter((x) => x <= maxVol).map((x) => <option key={x} value={x}>{x}%</option>)}</select>
        </label>
      </div>

      <div className="mt-4 grid gap-3 sm:grid-cols-3">
        <div className="rounded-lg border border-linea px-3 py-2">
          <div className="eyebrow">Valor actual</div>
          <div className="font-titulo text-2xl font-semibold tabular-nums text-tinta-900">{metrica === 'semana' ? formatear(base) : num(base)}</div>
          <div className="text-xs text-tinta-500">{metrica === 'semana' ? fecha(p.semanas[base]) : p.unidad}</div>
        </div>
        <div className="rounded-lg border border-linea px-3 py-2">
          <div className="eyebrow">Atrasar {pasoDias} días</div>
          <div className="font-titulo text-xl font-semibold tabular-nums text-tinta-900">{efecto(pasoDias, 0)}</div>
          <div className="text-xs text-tinta-500">Adelantar {pasoDias} días: {efecto(-pasoDias, 0)}</div>
        </div>
        <div className="rounded-lg border border-linea px-3 py-2">
          <div className="eyebrow">Volumen +{pasoVol}%</div>
          <div className="font-titulo text-xl font-semibold tabular-nums text-tinta-900">{efecto(0, pasoVol)}</div>
          <div className="text-xs text-tinta-500">Volumen −{pasoVol}%: {efecto(0, -pasoVol)}</div>
        </div>
      </div>

      <div className="mt-4 grid gap-5 xl:grid-cols-[minmax(0,560px)_1fr]">
        <div className="min-w-0">
          <div className="overflow-x-auto">
            <table className="w-full border-separate border-spacing-[2px] text-sm tabular-nums" aria-describedby="sens-leyenda">
              <caption className="pb-2 text-left text-xs text-tinta-500">Filas: cambio en fechas de cosecha. Columnas: cambio de volumen. Clic en una celda para verla en el gráfico.</caption>
              <thead>
                <tr>
                  <th className="px-2 py-1 text-left text-[11px] font-bold uppercase tracking-[0.3px] text-tinta-500">Fechas \ Volumen</th>
                  {vols.map((v) => <th key={v} className="px-2 py-1 text-center text-[11px] font-bold text-tinta-500">{v > 0 ? '+' : ''}{v}%</th>)}
                </tr>
              </thead>
              <tbody>
                {celdas.map((fila, r) => (
                  <tr key={dias[r]}>
                    <th className="whitespace-nowrap px-2 py-1 text-left text-xs font-bold text-tinta-500">{dias[r] === 0 ? 'Sin cambio' : `${dias[r] > 0 ? '+' : ''}${dias[r]} días`}</th>
                    {fila.map((c) => {
                      const col = color(c)
                      const actual = c.d === 0 && c.v === 0
                      const elegido = c.d === sel.d && c.v === sel.v
                      return (
                        <td key={c.v} className="p-0">
                          <button type="button" onClick={() => setSel({ d: c.d, v: c.v })} aria-pressed={elegido}
                            title={`${c.d > 0 ? '+' : ''}${c.d} días, ${c.v > 0 ? '+' : ''}${c.v}% volumen: ${metrica === 'semana' ? formatear(c.val) : num(c.val)} (${formatearDelta(c)})`}
                            className={`flex h-14 w-full min-w-[76px] flex-col items-center justify-center rounded-md text-xs leading-tight outline-offset-1 ${elegido ? 'outline outline-2 outline-tinta-900' : actual ? 'outline outline-2 outline-dashed outline-marca-700' : ''}`}
                            style={{ background: col.bg, color: col.fg }}>
                            <b className="text-[13px]">{formatear(c.val)}</b>
                            <span>{actual ? 'actual' : formatearDelta(c)}</span>
                          </button>
                        </td>
                      )
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div id="sens-leyenda" className="mt-2 flex flex-wrap items-center gap-3 text-xs text-tinta-500">
            <span className="inline-flex items-center gap-1"><span className="inline-flex">{[...MENOS].reverse().map((c) => <span key={c} className="h-3 w-4" style={{ background: c }} />)}</span> menos que el actual</span>
            <span className="inline-flex items-center gap-1"><span className="h-3 w-4" style={{ background: NEUTRO }} /> igual</span>
            <span className="inline-flex items-center gap-1"><span className="inline-flex">{MAS.map((c) => <span key={c} className="h-3 w-4" style={{ background: c }} />)}</span> más que el actual</span>
          </div>
        </div>
        <div className="min-w-0">
          <div className="mb-1 flex flex-wrap gap-x-4 gap-y-1 text-sm">
            {recorte.map((s, k) => (
              <span key={s.id} className="inline-flex items-center gap-1.5">
                <span className={k === 0 ? 'h-2.5 w-5 rounded-sm opacity-60' : 'h-[3px] w-5 rounded'} style={{ background: s.color }} />{s.nombre}
              </span>
            ))}
          </div>
          <Curva etiquetas={sems.map((s) => `S${semanaIso(s)}`)} detalle={sems.map((s) => `Semana ${semanaIso(s)} · ${fecha(s)}`)} series={recorte} unidad={p.unidad} editable={false} etiquetasPico={false} alto={340} />
          <div className="mt-2 flex flex-wrap items-center justify-end gap-3">
            <span className="text-sm text-tinta-500">
              {esBase ? 'Elige una celda distinta de la actual para aplicarla.' : `Mover cosecha a ${p.diasActual + sel.d > 0 ? '+' : ''}${p.diasActual + sel.d} días y volumen a ${((p.escalaActual * (1 + sel.v / 100) - 1) * 100).toFixed(0)}% en ${p.descripcionFiltro}.`}
            </span>
            {p.editable && (
              <button className="btn-primario" disabled={esBase || p.aplicando}
                onClick={() => p.onAplicar(p.diasActual + sel.d, p.escalaActual * (1 + sel.v / 100))}>
                {p.aplicando ? 'Aplicando…' : 'Aplicar a la curva'}
              </button>
            )}
          </div>
        </div>
      </div>
    </section>
  )
}
