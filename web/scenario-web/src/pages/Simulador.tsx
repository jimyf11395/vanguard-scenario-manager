import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post, descargar, P, type Curva as CurvaApi, type Escenario } from '../lib/api'
import { aplicar, sumar, TODO, type Ajuste, type Filtro } from '../lib/simulador'
import { compacto, fecha, fechaHora, num, semanaIso } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import Curva, { type SerieCurva } from '../components/Curva'
import Sensibilidad from '../components/Sensibilidad'
import Factores from '../components/Factores'
import { Aviso, Cargando, Estado, MensajeError, Segmentos } from '../components/ui'

// Paleta categórica validada (claro) a partir de la marca: azul Vanguard saturado para el borrador
// y hasta 3 comparaciones en orden fijo y estable.
const COLOR_BORRADOR = '#2B83B5'
const COLORES = ['#E08A3C', '#8E5FA8', '#2F9C77']
// Curva sin factores externos: gris neutro, solo como referencia.
const COLOR_SIN_FACTORES = '#8A95A1'

type Vista = 'semanal' | 'acumulado'
type Unidad = 'kg' | 'uc'

const TIPO_TXT: Record<string, string> = { DESPLAZAMIENTO: 'Mover cosecha', ESCALA: 'Volumen', PUNTO: 'Semana', RESTABLECER: 'Quitar ajustes' }

function describirFiltro(filtro: object, etiquetaSector: string): string {
  const f = filtro as Record<string, unknown>
  const p: string[] = []
  if (f.fundo && f.fundo !== '*') p.push(String(f.fundo))
  if (f.sector && f.sector !== '*') p.push(`${etiquetaSector} ${f.sector}`)
  if (f.variedad && f.variedad !== '*') p.push(String(f.variedad))
  if (f.anio && f.anio !== '*') p.push(`año ${f.anio}`)
  return p.length ? p.join(' · ') : 'Todo el escenario'
}

export default function Simulador() {
  const { id = '' } = useParams()
  const qc = useQueryClient()
  const curvaQ = useQuery({ queryKey: ['curva', id], queryFn: () => get<CurvaApi>(`${P}/escenarios/${id}/curva`) })
  const curva = curvaQ.data
  const campaniaId = curva?.escenario.campaniaId
  const escQ = useQuery({
    queryKey: ['escenarios', campaniaId],
    queryFn: () => get<Escenario[]>(`${P}/escenarios?campania=${campaniaId}`),
    enabled: !!campaniaId,
  })

  const [filtro, setFiltro] = useState<Filtro>(TODO)
  const [etapa, setEtapa] = useState<string>('')
  const [unidad, setUnidad] = useState<Unidad>('kg')
  const [vista, setVista] = useState<Vista>('semanal')
  const [comparar, setComparar] = useState<Record<string, number> | null>(null)
  const [aviso, setAviso] = useState('')
  const [pendientes, setPendientes] = useState<Ajuste[]>([])
  const [verTabla, setVerTabla] = useState(false)
  const [verSens, setVerSens] = useState(false)
  const [aplicando, setAplicando] = useState(false)
  const [errorSens, setErrorSens] = useState<unknown>(null)

  useEffect(() => {
    if (curva && !etapa) setEtapa(curva.etapas.some((e) => e.codigo === 'KG_EXPORTABLE') ? 'KG_EXPORTABLE' : curva.escenario.etapaBase)
  }, [curva, etapa])

  // Comparaciones por defecto: últimos publicados/validados y el presupuesto.
  const candidatos = useMemo(() => (escQ.data ?? []).filter((e) => e.id !== id && e.estado !== 'BORRADOR'), [escQ.data, id])
  useEffect(() => {
    if (comparar !== null || !escQ.data) return
    const orden = [...candidatos].sort((a, b) => (a.estado === 'PUBLICADO' ? 0 : 1) - (b.estado === 'PUBLICADO' ? 0 : 1) || b.fechaCorte.localeCompare(a.fechaCorte))
    const sel: string[] = orden.filter((e) => e.tipo === 'FORECAST').slice(0, 2).map((e) => e.id)
    const ppto = orden.find((e) => e.tipo === 'PRESUPUESTO')
    if (ppto) sel.push(ppto.id)
    for (const e of orden) if (sel.length < 3 && !sel.includes(e.id)) sel.push(e.id)
    const m: Record<string, number> = {}
    sel.slice(0, 3).forEach((s, i) => (m[s] = i))
    setComparar(m)
  }, [escQ.data, candidatos, comparar])

  const idsComparar = Object.entries(comparar ?? {}).sort((a, b) => a[1] - b[1]).map(([k]) => k)
  const compQ = useQueries({
    queries: idsComparar.map((cid) => ({ queryKey: ['curva', cid], queryFn: () => get<CurvaApi>(`${P}/escenarios/${cid}/curva`) })),
  })

  const ajusteM = useMutation({
    mutationFn: (a: { tipo: Ajuste['tipo']; filtro: Filtro; semana?: string; valor: number }) =>
      post<CurvaApi>(`${P}/escenarios/${id}/ajustes`, a),
    onSuccess: (nueva) => {
      qc.setQueryData(['curva', id], nueva)
      qc.invalidateQueries({ queryKey: ['escenarios'] })
      setPendientes([])
    },
    onError: () => setPendientes([]),
  })
  const estadoM = useMutation({
    mutationFn: (accion: 'publicar' | 'archivar') => post<Escenario>(`${P}/escenarios/${id}/${accion}`, { comentario: '' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['curva', id] })
      qc.invalidateQueries({ queryKey: ['escenarios'] })
    },
  })

  const editable = !!curva && curva.escenario.estado === 'VALIDADO' && tieneRol(ROL.planificador)

  // ---------------------------------------------------------------- cálculo
  const calc = useMemo(() => {
    if (!curva || !etapa) return null
    const cam = curva.campania
    const ajustesServidor: Ajuste[] = curva.ajustes.map((a) => ({
      tipo: a.tipo,
      filtro: { fundo: String(a.filtro.fundo ?? '*'), sector: String(a.filtro.sector ?? '*'), variedad: String(a.filtro.variedad ?? '*'), anio: String(a.filtro.anio ?? '*') },
      semana: curva.semanas.indexOf(a.semana),
      valor: a.valor,
    }))
    const estados = aplicar(curva.grupos, [...ajustesServidor, ...pendientes])
    const usarServidor = pendientes.length === 0
    const kgUc = cam.kgUnidadComercial
    const unidadFactor = unidad === 'uc' && etapa === 'KG_EXPORTABLE' ? 1 / kgUc : 1
    const fEtapa = (c: CurvaApi) => c.etapas.find((e) => e.codigo === etapa)?.factor

    // semanas: unión de todas, recortada a donde hay volumen
    const todas = new Set<string>(curva.semanas)
    const comps = compQ.map((q) => q.data).filter((c): c is CurvaApi => !!c)
    comps.forEach((c) => c.semanas.forEach((s) => todas.add(s)))
    let semanas = [...todas].sort()
    const serieEn = (sem: string[], vals: number[]) => {
      const m = new Map(sem.map((s, i) => [s, vals[i] ?? 0]))
      return semanas.map((s) => m.get(s) ?? 0)
    }
    const propia = serieEn(curva.semanas, sumar(estados, filtro, curva.semanas.length, usarServidor))
    const sinFx = curva.grupos.map((g) => ({ ...g, factores: undefined }))
    const original = serieEn(curva.semanas, sumar(aplicar(sinFx, []), filtro, curva.semanas.length, false))
    // aporte de los factores externos en el filtro (para dibujar la curva "sin factores")
    const aporte = new Array(curva.semanas.length).fill(0)
    curva.grupos.forEach((g) => { if (aplicarFiltro(filtro, g)) (g.factores ?? []).forEach((v, i) => { aporte[i] += v }) })
    const hayFactores = aporte.some((v) => Math.abs(v) > 0.5)
    const aporteSerie = serieEn(curva.semanas, aporte)
    const series = [{ id: id, nombre: curva.escenario.nombre, color: COLOR_BORRADOR, base: propia, factor: fEtapa(curva) ?? 0, area: true, origen: curva.escenario }]
    comps.forEach((c) => {
      const est = aplicar(c.grupos, [])
      series.push({
        id: c.escenario.id,
        nombre: c.escenario.nombre,
        color: COLORES[comparar?.[c.escenario.id] ?? 0],
        base: serieEn(c.semanas, sumar(est, filtro, c.semanas.length, true)),
        factor: fEtapa(c) ?? 0,
        area: false,
        origen: c.escenario,
      })
    })
    let lo = semanas.length, hi = -1
    series.forEach((s) => s.base.forEach((v, i) => { if (v > 0.5) { lo = Math.min(lo, i); hi = Math.max(hi, i) } }))
    if (hi < 0) { lo = 0; hi = semanas.length - 1 }
    lo = Math.max(0, lo - 2)
    hi = Math.min(semanas.length - 1, hi + 2)
    const recorte = (a: number[]) => a.slice(lo, hi + 1)
    semanas = semanas.slice(lo, hi + 1)
    const mostrar = (a: number[], f: number) => {
      let acc = 0
      return recorte(a).map((v) => {
        const x = v * f * unidadFactor
        if (vista === 'acumulado') { acc += x; return acc }
        return x
      })
    }
    const visibles = series.map((s) => ({ ...s, valores: s.factor ? mostrar(s.base, s.factor) : semanas.map(() => null) }))
    const totales = series.map((s) => (s.factor ? recorte(s.base).reduce((x, y) => x + y, 0) * s.factor * unidadFactor : null))
    const sinFactores = hayFactores && series[0].factor ? mostrar(propia.map((v, i) => Math.max(0, v - aporteSerie[i])), series[0].factor) : null
    const totalOriginal = recorte(original).reduce((x, y) => x + y, 0) * (series[0].factor || 0) * unidadFactor
    const prop = recorte(propia).map((v) => v * (series[0].factor || 0) * unidadFactor)
    let pico = 0
    prop.forEach((v, i) => { if (v > prop[pico]) pico = i })
    const conVol = prop.map((v, i) => (v > 0.5 ? i : -1)).filter((i) => i >= 0)
    const primero = estados.find((e) => aplicarFiltro(filtro, e.g))
    return {
      semanas, visibles, totales, totalOriginal, prop, pico, conVol, offset: lo,
      dias: primero?.dias ?? 0, escala: primero?.escala ?? 1, unidadFactor, factorPropio: series[0].factor,
      ajustesLocales: [...ajustesServidor, ...pendientes],
      sinFactores,
    }
  }, [curva, etapa, unidad, vista, filtro, pendientes, compQ, comparar, id])

  if (curvaQ.isLoading) return <Cargando texto="Cargando curva…" />
  if (curvaQ.error) return <MensajeError error={curvaQ.error} />
  if (!curva || !calc) return <Cargando />

  const cam = curva.campania
  const esc = curva.escenario
  const etiquetaSector = cam.etiquetaSector
  const unidadTxt = unidad === 'uc' && etapa === 'KG_EXPORTABLE' ? cam.unidadComercial.toLowerCase() : curva.etapas.find((e) => e.codigo === etapa)?.nombre.toLowerCase() ?? 'kg'
  const opciones = (campo: 'fundo' | 'sector' | 'variedad' | 'anio') =>
    [...new Set(curva.grupos.filter((g) => aplicarFiltro({ ...filtro, [campo]: '*', ...(campo === 'fundo' ? { sector: '*' } : {}) }, g)).map((g) => String(g[campo])))].sort((a, b) => a.localeCompare(b, 'es', { numeric: true }))
  const filtroActivo = JSON.stringify(filtro) !== JSON.stringify(TODO)

  const enviar = (a: Ajuste, semanaIsoTxt?: string) => {
    setPendientes((p) => [...p, a])
    ajusteM.mutate({ tipo: a.tipo, filtro: a.filtro, semana: semanaIsoTxt, valor: a.valor })
  }
  const onPunto = (i: number, valorMostrado: number) => {
    const semana = calc.semanas[i]
    const j = curva.semanas.indexOf(semana)
    if (j < 0 || !calc.factorPropio) return
    const kgBase = valorMostrado / calc.unidadFactor / calc.factorPropio
    enviar({ tipo: 'PUNTO', filtro, semana: j, valor: kgBase }, semana)
  }

  const toggleComparar = (cid: string) => {
    setAviso('')
    const m = { ...(comparar ?? {}) }
    if (cid in m) delete m[cid]
    else {
      const libre = [0, 1, 2].find((s) => !Object.values(m).includes(s))
      if (libre === undefined) { setAviso('Máximo 3 comparaciones. Quita una antes de agregar otra.'); return }
      m[cid] = libre
    }
    setComparar(m)
  }

  const etiquetas = calc.semanas.map((s) => `S${semanaIso(s)}`)
  const detalle = calc.semanas.map((s) => `Semana ${semanaIso(s)} · ${fecha(s)}`)
  const seriesCurva: SerieCurva[] = calc.visibles.map((s) => ({ id: s.id, nombre: s.nombre, color: s.color, valores: s.valores, area: s.area }))
  if (calc.sinFactores) seriesCurva.push({ id: 'sin-factores', nombre: 'Sin factores externos', color: COLOR_SIN_FACTORES, valores: calc.sinFactores })
  const total = calc.totales[0] ?? 0

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="text-xs font-semibold uppercase tracking-wider text-tinta-500">
            <Link to="/agricola/escenarios" className="hover:text-marca-600">Proyecciones agrícolas</Link> · {esc.cultivoNombre} · campaña {esc.campaniaCodigo}
          </div>
          <h1 className="mt-1 flex flex-wrap items-center gap-3 text-2xl font-semibold">
            <span className="inline-block h-3 w-6 rounded-sm" style={{ background: COLOR_BORRADOR }} aria-hidden />
            {esc.nombre} <Estado estado={esc.estado} />
          </h1>
          <p className="mt-1 text-sm text-tinta-500">
            Origen: {esc.nombreOrigen || '—'} · corte {fecha(esc.fechaCorte)} · {esc.lotes} lotes · cargado por {esc.creadoPor} el {fechaHora(esc.creadoEn)}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button className={verSens ? 'btn-primario' : 'btn'} aria-pressed={verSens} onClick={() => setVerSens(!verSens)}>
            {verSens ? 'Cerrar sensibilidad' : 'Análisis de sensibilidad'}
          </button>
          <button className="btn" onClick={() => descargar(`${P}/escenarios/${id}/exportar`, 'escenario.xlsx')}>Exportar Excel estándar</button>
          {tieneRol(ROL.aprobador) && esc.estado === 'VALIDADO' && (
            <button className="btn-primario" disabled={estadoM.isPending} onClick={() => estadoM.mutate('publicar')}>Publicar escenario</button>
          )}
          {tieneRol(ROL.aprobador) && esc.estado !== 'ARCHIVADO' && (
            <button className="btn" disabled={estadoM.isPending} onClick={() => estadoM.mutate('archivar')}>Archivar</button>
          )}
        </div>
      </div>
      <MensajeError error={estadoM.error} />
      {esc.estado === 'PUBLICADO' && <Aviso tono="hoja">Escenario publicado: la curva ya no se puede ajustar. Para corregirla, carga una nueva versión.</Aviso>}
      {esc.estado === 'VALIDADO' && !tieneRol(ROL.planificador) && <Aviso tono="uva">Solo los planners pueden ajustar la curva. Tú puedes revisarla y publicarla.</Aviso>}

      <section className="tarjeta p-4">
        <div className="flex flex-wrap items-end gap-x-5 gap-y-3">
          {(['fundo', 'sector', 'variedad', 'anio'] as const).map((campo) => {
            const ops = opciones(campo)
            const titulo = campo === 'sector' ? etiquetaSector : campo === 'anio' ? 'Año productivo' : campo === 'fundo' ? 'Fundo' : 'Variedad'
            if (ops.length <= 1 && campo !== 'variedad' && campo !== 'fundo') return null
            return (
              <label key={campo} className="campo">
                <span>{titulo}</span>
                <select className="input max-w-[220px]" value={filtro[campo]}
                  onChange={(e) => setFiltro({ ...filtro, [campo]: e.target.value, ...(campo === 'fundo' ? { sector: '*' } : {}) })}>
                  <option value="*">Todos</option>
                  {ops.map((o) => <option key={o} value={o}>{o === '0' && campo === 'anio' ? 'Sin dato' : o}</option>)}
                </select>
              </label>
            )
          })}
          <div className="campo">
            <span>Etapa</span>
            <Segmentos etiqueta="Etapa" valor={etapa} onChange={(v) => { setEtapa(v); if (v !== 'KG_EXPORTABLE') setUnidad('kg') }}
              opciones={curva.etapas.map((e) => ({ v: e.codigo, t: e.nombre }))} />
          </div>
          <div className="campo">
            <span>Unidad</span>
            <Segmentos etiqueta="Unidad" valor={unidad} onChange={setUnidad}
              opciones={[{ v: 'kg', t: 'Kg' }, { v: 'uc', t: cam.unidadComercial, deshabilitado: etapa !== 'KG_EXPORTABLE' || cam.kgUnidadComercial === 1 }]} />
          </div>
          <div className="campo">
            <span>Vista</span>
            <Segmentos etiqueta="Vista" valor={vista} onChange={setVista} opciones={[{ v: 'semanal', t: 'Semanal' }, { v: 'acumulado', t: 'Acumulado' }]} />
          </div>
          {filtroActivo && <button className="btn" onClick={() => setFiltro(TODO)}>Limpiar filtros</button>}
        </div>

        <div className="mt-4">
          <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Comparar con (máx. 3)</div>
          <div className="mt-1.5 flex flex-wrap gap-1.5">
            {candidatos.length === 0 && <span className="text-sm text-tinta-500">No hay otros escenarios validados o publicados en esta campaña.</span>}
            {candidatos.map((e) => {
              const on = comparar && e.id in comparar
              return (
                <button key={e.id} type="button" aria-pressed={!!on} onClick={() => toggleComparar(e.id)}
                  className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-sm ${on ? 'border-tinta-900' : 'border-linea'} bg-white`}>
                  <span className="h-2.5 w-2.5 rounded-full border" style={on ? { background: COLORES[comparar![e.id]], borderColor: 'transparent' } : { borderColor: '#8f8b9c' }} />
                  {e.nombre}
                  <span className="text-xs text-tinta-500">{e.nombreOrigen}</span>
                </button>
              )
            })}
          </div>
          {aviso && <div className="mt-1 text-sm text-ambar-700" aria-live="polite">{aviso}</div>}
        </div>

        <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-md border border-linea px-3 py-2">
            <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Total {esc.nombre}</div>
            <div className="text-2xl font-semibold tabular-nums">{num(total)}</div>
            <div className="text-xs text-tinta-500">
              {unidadTxt} · {describirFiltro(filtro, etiquetaSector)}
              {Math.abs(total - calc.totalOriginal) > 1 && <> · importado {num(calc.totalOriginal)}</>}
            </div>
          </div>
          <div className="rounded-md border border-linea px-3 py-2">
            <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Diferencia vs</div>
            <ul className="mt-1 space-y-0.5 text-sm tabular-nums">
              {calc.visibles.slice(1).map((s, k) => {
                const t = calc.totales[k + 1]
                if (t == null) return <li key={s.id} className="text-tinta-500">{s.nombre}: etapa no disponible</li>
                const pct = t ? ((total - t) / t) * 100 : 0
                return (
                  <li key={s.id} className="flex justify-between gap-2">
                    <span className="flex min-w-0 items-center gap-1.5 truncate"><span className="h-2 w-2 flex-none rounded-full" style={{ background: s.color }} />{s.nombre}</span>
                    <span className={Math.abs(pct) < 0.05 ? '' : pct > 0 ? 'text-hoja-700' : 'text-red-700'}>{pct > 0 ? '+' : ''}{pct.toFixed(1)}% · {total - t >= 0 ? '+' : ''}{compacto(total - t)}</span>
                  </li>
                )
              })}
              {calc.visibles.length === 1 && <li className="text-tinta-500">Elige un escenario para comparar.</li>}
            </ul>
          </div>
          <div className="rounded-md border border-linea px-3 py-2">
            <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Semana pico</div>
            <div className="text-2xl font-semibold tabular-nums">S{semanaIso(calc.semanas[calc.pico] ?? curva.semanas[0])}</div>
            <div className="text-xs text-tinta-500">{fecha(calc.semanas[calc.pico])} · {num(calc.prop[calc.pico] ?? 0)} {unidadTxt}</div>
          </div>
          <div className="rounded-md border border-linea px-3 py-2">
            <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Ventana de cosecha</div>
            <div className="text-2xl font-semibold tabular-nums">
              {calc.conVol.length ? `S${semanaIso(calc.semanas[calc.conVol[0]])} – S${semanaIso(calc.semanas[calc.conVol[calc.conVol.length - 1]])}` : 'Sin volumen'}
            </div>
            <div className="text-xs text-tinta-500">{calc.conVol.length ? `${fecha(calc.semanas[calc.conVol[0]])} a ${fecha(calc.semanas[calc.conVol[calc.conVol.length - 1]])} · ${calc.conVol.length} semanas` : ''}</div>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap gap-x-4 gap-y-1 text-sm">
          {seriesCurva.map((s, k) => (
            <span key={s.id} className="inline-flex items-center gap-1.5">
              <span className={k === 0 ? 'h-2.5 w-5 rounded-sm opacity-60' : 'h-[3px] w-5 rounded'} style={{ background: s.color }} />{s.nombre}
            </span>
          ))}
        </div>
        <Curva etiquetas={etiquetas} detalle={detalle} series={seriesCurva} unidad={unidadTxt} editable={editable && vista === 'semanal' && !ajusteM.isPending} onPunto={onPunto} />
        <p className="text-xs text-tinta-500">
          {editable
            ? vista === 'semanal' ? 'Arrastra un punto azul hacia arriba o abajo para ajustar esa semana. El cambio se reparte entre los lotes del filtro según lo que aporta cada uno.' : 'En vista acumulada no se arrastran puntos; cambia a Semanal para ajustar.'
            : 'Vista de solo lectura.'}
          {' '}Semanas ISO 8601 (lunes a domingo).
        </p>

        {editable && (
          <div className="mt-4 grid gap-4 border-t border-linea pt-4 md:grid-cols-[1fr_1fr_auto]">
            <Deslizador etiqueta="Mover cosecha (simula cambio de poda)" min={-21} max={21} valor={calc.dias} sufijo=" días"
              onSoltar={(v) => enviar({ tipo: 'DESPLAZAMIENTO', filtro, semana: -1, valor: v })} />
            <Deslizador etiqueta="Ajustar volumen" min={-30} max={30} valor={Math.round((calc.escala - 1) * 100)} sufijo="%"
              onSoltar={(v) => enviar({ tipo: 'ESCALA', filtro, semana: -1, valor: 1 + v / 100 })} />
            <div className="flex items-end">
              <button className="btn" disabled={ajusteM.isPending} onClick={() => enviar({ tipo: 'RESTABLECER', filtro, semana: -1, valor: 0 })}>
                Quitar ajustes de {filtroActivo ? 'este filtro' : 'todo'}
              </button>
            </div>
            <p className="text-xs text-tinta-500 md:col-span-3">
              Los controles se aplican a: <b>{describirFiltro(filtro, etiquetaSector)}</b>.
              {ajusteM.isPending && ' Recalculando por lote…'}
            </p>
            <div className="md:col-span-3"><MensajeError error={ajusteM.error} /></div>
          </div>
        )}
      </section>

      <Factores escenarioId={id} curva={curva} editable={editable} factor={(calc.factorPropio || 0) * calc.unidadFactor} unidad={unidadTxt}
        onCurva={(c) => qc.setQueryData(['curva', id], c)} />

      {verSens && (
        <>
          <Sensibilidad grupos={curva.grupos} semanas={curva.semanas} ajustes={calc.ajustesLocales} filtro={filtro}
            factor={(calc.factorPropio || 0) * calc.unidadFactor} unidad={unidadTxt} descripcionFiltro={describirFiltro(filtro, etiquetaSector)}
            diasActual={calc.dias} escalaActual={calc.escala} editable={editable} aplicando={aplicando}
            colores={{ actual: COLOR_BORRADOR, seleccion: COLORES[0], temprano: COLORES[1], tardio: COLORES[2] }}
            onAplicar={async (dias, escala) => {
              setAplicando(true)
              setErrorSens(null)
              try {
                await post(`${P}/escenarios/${id}/ajustes`, { tipo: 'DESPLAZAMIENTO', filtro, valor: dias, comentario: 'Desde análisis de sensibilidad' })
                const nueva = await post<CurvaApi>(`${P}/escenarios/${id}/ajustes`, { tipo: 'ESCALA', filtro, valor: Math.round(escala * 10000) / 10000, comentario: 'Desde análisis de sensibilidad' })
                qc.setQueryData(['curva', id], nueva)
                qc.invalidateQueries({ queryKey: ['escenarios'] })
              } catch (e) {
                setErrorSens(e)
                qc.invalidateQueries({ queryKey: ['curva', id] })
              } finally {
                setAplicando(false)
              }
            }} />
          <MensajeError error={errorSens} />
        </>
      )}

      <div className="grid gap-4 lg:grid-cols-[1fr_380px]">
        <section className="tarjeta min-w-0">
          <div className="flex items-center justify-between border-b border-linea px-4 py-2">
            <h2 className="text-sm font-semibold">Tabla semanal</h2>
            <button className="btn" onClick={() => setVerTabla(!verTabla)}>{verTabla ? 'Ocultar' : 'Mostrar'}</button>
          </div>
          {verTabla && (
            <div className="max-h-[420px] overflow-auto">
              <table className="tabla">
                <thead><tr><th>Semana</th><th>Inicio</th>{seriesCurva.map((s) => <th key={s.id} className="text-right">{s.nombre}</th>)}{seriesCurva.length > 1 && <th className="text-right">Δ vs {seriesCurva[1].nombre}</th>}</tr></thead>
                <tbody>
                  {calc.semanas.map((s, i) => (
                    <tr key={s}>
                      <td>S{semanaIso(s)}</td><td>{fecha(s)}</td>
                      {seriesCurva.map((x) => <td key={x.id} className="text-right">{x.valores[i] == null ? '—' : num(x.valores[i]!)}</td>)}
                      {seriesCurva.length > 1 && <td className="text-right">{seriesCurva[1].valores[i] == null ? '—' : num((seriesCurva[0].valores[i] ?? 0) - (seriesCurva[1].valores[i] ?? 0))}</td>}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
        <section className="tarjeta min-w-0">
          <h2 className="border-b border-linea px-4 py-2 text-sm font-semibold">Ajustes registrados <span className="font-normal text-tinta-500">({curva.ajustes.length})</span></h2>
          <ol className="max-h-[420px] divide-y divide-linea overflow-auto text-sm">
            {curva.ajustes.length === 0 && <li className="px-4 py-3 text-tinta-500">Sin ajustes. La curva es la del Excel importado.</li>}
            {[...curva.ajustes].reverse().map((a) => (
              <li key={a.orden} className="px-4 py-2">
                <div className="flex justify-between gap-2">
                  <b>{TIPO_TXT[a.tipo]} {a.tipo === 'DESPLAZAMIENTO' ? `${a.valor > 0 ? '+' : ''}${num(a.valor)} días` : a.tipo === 'ESCALA' ? `${a.valor >= 1 ? '+' : ''}${num((a.valor - 1) * 100)}%` : a.tipo === 'PUNTO' ? `S${semanaIso(a.semana)} → ${num(a.valor)} kg base` : ''}</b>
                  <span className="text-xs text-tinta-500">#{a.orden}</span>
                </div>
                <div className="text-xs text-tinta-500">{describirFiltro(a.filtro, etiquetaSector)} · {a.usuario} · {fechaHora(a.fecha)}</div>
              </li>
            ))}
          </ol>
        </section>
      </div>
    </div>
  )
}

function aplicarFiltro(f: Filtro, g: { fundo: string; sector: string; variedad: string; anio: number }) {
  return (f.fundo === '*' || f.fundo === g.fundo) && (f.sector === '*' || f.sector === g.sector) &&
    (f.variedad === '*' || f.variedad === g.variedad) && (f.anio === '*' || String(g.anio) === f.anio)
}

function Deslizador({ etiqueta, min, max, valor, sufijo, onSoltar }: { etiqueta: string; min: number; max: number; valor: number; sufijo: string; onSoltar: (v: number) => void }) {
  const [v, setV] = useState(valor)
  useEffect(() => setV(valor), [valor])
  const idc = etiqueta.replace(/\W+/g, '-')
  return (
    <label htmlFor={idc} className="flex flex-col gap-1 text-sm">
      <span className="flex justify-between"><span>{etiqueta}</span><b className="tabular-nums">{v > 0 ? '+' : ''}{v}{sufijo}</b></span>
      <input id={idc} type="range" min={min} max={max} step={1} value={v} className="accent-[#2B83B5]"
        onChange={(e) => setV(+e.target.value)}
        onPointerUp={() => v !== valor && onSoltar(v)}
        onKeyUp={(e) => (e.key.startsWith('Arrow') || e.key === 'Home' || e.key === 'End') && v !== valor && onSoltar(v)} />
    </label>
  )
}
