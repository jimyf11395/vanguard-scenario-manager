import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  del, get, post, put, P,
  type ConsultaIaHistorial, type ContextoFactores, type Curva as CurvaApi, type FactorServidor, type LoteFactor, type NuevoFactor,
  type PropuestaIa, type SimulacionFactores, type SugerenciaIa, type TipoCatalogo, type TipoFactor,
} from '../lib/api'
import { compacto, fecha, fechaHora, num, semanaIso } from '../lib/formato'
import Curva from './Curva'
import { Aviso, Cargando, MensajeError, Segmentos } from './ui'

/** Color por tipo de factor (paleta categórica del simulador, orden fijo). */
export const COLOR_TIPO: Record<TipoFactor, string> = {
  CLIMA: '#E08A3C', ENOS: '#C4566A', HUELGA: '#8E5FA8', PODA: '#2F9C77', SANIDAD: '#B8962E',
  MANO_OBRA: '#2B83B5', LOGISTICA: '#6B7A8F', HIDRICO: '#4FA3A5', OTRO: '#8A95A1',
}
const COLOR_ACTUAL = '#2B83B5'
const COLOR_CON = '#C4566A'

const TODO_ALCANCE = { fundo: '*', sector: '*', variedad: '*', anio: '*' }

function nombreTipo(ctx: ContextoFactores | undefined, tipo: string, subtipo?: string) {
  const t = ctx?.catalogo.find((x) => x.codigo === tipo)
  const s = t?.subtipos.find((x) => x.codigo === subtipo)
  return s && t && t.subtipos.length > 1 ? s.nombre : t?.nombre ?? tipo
}

function signo(v: number) {
  return v > 0 ? `+${num(v)}` : num(v)
}

/** Efecto en palabras: "adelanta 8 días · volumen −15 %", "cosecha −70 % (recupera 40 % en 1 sem.)". */
export function describirEfecto(f: Pick<NuevoFactor, 'tipo' | 'parametros'>): string {
  const p = f.parametros ?? {}
  if (f.tipo === 'PODA') {
    const v = Object.values(p.lotes ?? {})
    if (!v.length) return 'Sin lotes'
    const min = Math.min(...v), max = Math.max(...v)
    return `${v.length} lote${v.length > 1 ? 's' : ''} · ${min === max ? `${signo(min)} días` : `${signo(min)} a ${signo(max)} días`}`
  }
  const t: string[] = []
  if (p.dias) t.push(`${p.dias < 0 ? 'adelanta' : 'retrasa'} ${num(Math.abs(p.dias))} días`)
  if (p.volumenPct) t.push(`volumen ${signo(p.volumenPct)} %`)
  if (p.capacidadPct) t.push(`cosecha −${num(p.capacidadPct)} %${p.recuperaPct ? ` (recupera ${num(p.recuperaPct)} % en ${p.semanasRecuperacion ?? 0} sem.)` : ' (no se recupera)'}`)
  return t.join(' · ') || 'Sin efecto'
}

function describirAlcance(a: Record<string, string> | undefined, etiquetaSector: string) {
  const p: string[] = []
  if (a?.fundo && a.fundo !== '*') p.push(a.fundo)
  if (a?.sector && a.sector !== '*') p.push(`${etiquetaSector} ${a.sector}`)
  if (a?.variedad && a.variedad !== '*') p.push(a.variedad)
  if (a?.anio && a.anio !== '*') p.push(`año ${a.anio}`)
  return p.length ? p.join(' · ') : 'Todos los lotes'
}

function ventana(desde: string | null, hasta: string | null) {
  if (!desde && !hasta) return 'Toda la campaña'
  return `${fecha(desde, false)} – ${fecha(hasta)}`
}

function aNuevo(f: FactorServidor): NuevoFactor {
  return {
    tipo: f.tipo, subtipo: f.subtipo, intensidad: f.intensidad, nombre: f.nombre, descripcion: f.descripcion,
    alcance: { ...TODO_ALCANCE, ...f.alcance }, desde: f.desde, hasta: f.hasta, probabilidad: f.probabilidad,
    parametros: f.parametros, fuente: f.fuente, activo: f.activo, origen: f.origen, sugerenciaId: f.sugerenciaId,
  }
}

function presetDe(ctx: ContextoFactores, tipo: TipoCatalogo, subtipo: string, intensidad: string) {
  const s = tipo.subtipos.find((x) => x.codigo === subtipo) ?? tipo.subtipos[0]
  return s?.valores[ctx.cultivo]?.[intensidad]
}

function nuevoBorrador(ctx: ContextoFactores, tipo: TipoCatalogo): NuevoFactor {
  const s = tipo.subtipos[0]
  const niveles = Object.keys(s?.valores[ctx.cultivo] ?? {})
  const intensidad = niveles.includes('MODERADA') ? 'MODERADA' : niveles.includes('MODERADO') ? 'MODERADO' : niveles[0] ?? ''
  return {
    tipo: tipo.codigo, subtipo: s?.codigo ?? '', intensidad,
    nombre: tipo.codigo === 'PODA' ? 'Cambio de poda' : `${s?.nombre ?? tipo.nombre}${intensidad ? ` ${intensidad.toLowerCase()}` : ''}`,
    descripcion: '', alcance: { ...TODO_ALCANCE }, desde: null, hasta: null, probabilidad: s?.probabilidad ?? 100,
    parametros: tipo.codigo === 'PODA' ? { lotes: {}, fechas: {} } : { ...(presetDe(ctx, tipo, s?.codigo ?? '', intensidad) ?? {}) },
    fuente: '', activo: true, origen: 'MANUAL',
  }
}

/** Suma los totales en la unidad que se está viendo. */
const total = (a: number[]) => a.reduce((x, y) => x + y, 0)

// =================================================================================================

export default function Factores({ escenarioId, curva, editable, factor, unidad, onCurva }: {
  escenarioId: string
  curva: CurvaApi
  editable: boolean
  /** Convierte kg base a lo que se está viendo (etapa y unidad). */
  factor: number
  unidad: string
  onCurva: (c: CurvaApi) => void
}) {
  const qc = useQueryClient()
  const ctxQ = useQuery({ queryKey: ['factores-ctx', escenarioId], queryFn: () => get<ContextoFactores>(`${P}/escenarios/${escenarioId}/factores/contexto`) })
  const ctx = ctxQ.data
  const [edicion, setEdicion] = useState<{ id?: string; borrador: NuevoFactor; alGuardar?: () => void } | null>(null)
  const [verIa, setVerIa] = useState(false)
  const etiquetaSector = curva.campania.etiquetaSector

  const listo = (c: CurvaApi) => {
    onCurva(c)
    qc.invalidateQueries({ queryKey: ['escenarios'] })
  }
  const guardarM = useMutation({
    mutationFn: (x: { id?: string; f: NuevoFactor; alGuardar?: () => void }) =>
      x.id ? put<CurvaApi>(`${P}/escenarios/${escenarioId}/factores/${x.id}`, x.f) : post<CurvaApi>(`${P}/escenarios/${escenarioId}/factores`, x.f),
    onSuccess: (c, x) => { listo(c); setEdicion(null); x.alGuardar?.() },
  })
  const quitarM = useMutation({
    mutationFn: async (id: string) => {
      await del(`${P}/escenarios/${escenarioId}/factores/${id}`)
      return get<CurvaApi>(`${P}/escenarios/${escenarioId}/curva`)
    },
    onSuccess: listo,
  })

  const sin = useMemo(() => curva.grupos.reduce((a, g) => a + total(g.ajustado) - total(g.factores ?? []), 0), [curva])
  const con = useMemo(() => curva.grupos.reduce((a, g) => a + total(g.ajustado), 0), [curva])
  const maxAbs = Math.max(1, ...curva.factores.map((f) => Math.abs(f.impactoKg)), ...curva.factores.map((f) => f.kgMovidos))
  const activos = curva.factores.filter((f) => f.activo)

  return (
    <section className="tarjeta" aria-labelledby="titulo-factores">
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-linea px-4 py-3">
        <div className="min-w-0">
          <h2 id="titulo-factores" className="text-base font-semibold">Factores externos <span className="font-normal text-tinta-500">({curva.factores.length})</span></h2>
          <p className="text-xs text-tinta-500">
            Clima, El Niño, huelgas, poda por lote y otros. Se aplican por lote después de los ajustes manuales, ponderados por su probabilidad.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button className={verIa ? 'btn-primario' : 'btn'} aria-pressed={verIa} onClick={() => setVerIa(!verIa)}>
            {verIa ? 'Cerrar asistente' : 'Asistente IA'}
          </button>
          {editable && ctx && (
            <TiposMenu catalogo={ctx.catalogo} onElegir={(t) => setEdicion({ borrador: nuevoBorrador(ctx, t) })} />
          )}
        </div>
      </div>

      {curva.factores.length > 0 && (
        <div className="grid gap-3 border-b border-linea px-4 py-3 sm:grid-cols-3">
          {[
            ['Sin factores', num(sin * factor)],
            ['Con factores', num(con * factor)],
            ['Efecto de los factores', `${con - sin >= 0 ? '+' : ''}${compacto((con - sin) * factor)} · ${sin ? `${((con - sin) / sin * 100).toFixed(1)} %` : '—'}`],
          ].map(([t, v]) => (
            <div key={t}>
              <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">{t}</div>
              <div className={`text-xl font-semibold tabular-nums ${t.startsWith('Efecto') && con < sin ? 'text-red-700' : ''}`}>{v}</div>
              <div className="text-xs text-tinta-500">{unidad} · todo el escenario · {activos.length} activo{activos.length === 1 ? '' : 's'}</div>
            </div>
          ))}
        </div>
      )}

      {/* el panel queda montado al ocultarlo para no perder la última respuesta */}
      {ctx && (
        <div hidden={!verIa}>
          <PanelIa escenarioId={escenarioId} ctx={ctx} editable={editable} factor={factor} unidad={unidad} etiquetaSector={etiquetaSector}
            guardando={guardarM.isPending} existentes={curva.factores}
            onAgregar={(f, ok) => guardarM.mutate({ f, alGuardar: ok })}
            onRevisar={(f, ok) => { guardarM.reset(); setEdicion({ borrador: f, alGuardar: ok }) }} />
        </div>
      )}

      <MensajeError error={ctxQ.error ?? quitarM.error ?? (edicion ? null : guardarM.error)} />
      {curva.factores.length === 0 && !verIa && (
        <p className="px-4 py-4 text-sm text-tinta-500">
          Sin factores. {editable ? 'Agrega uno con «Agregar factor» o pide propuestas al asistente.' : 'La curva no tiene ajustes por factores externos.'}
        </p>
      )}
      {curva.factores.length > 0 && (
        <ul className="divide-y divide-linea">
          {curva.factores.map((f) => {
            const soloMueve = Math.abs(f.impactoKg) < 1 && f.kgMovidos > 0
            const ancho = Math.round((Math.abs(soloMueve ? f.kgMovidos : f.impactoKg) / maxAbs) * 100)
            return (
              <li key={f.id} className={`grid gap-3 px-4 py-3 md:grid-cols-[auto_1fr_220px_auto] md:items-center ${f.activo ? '' : 'opacity-60'}`}>
                <label className="flex items-center gap-2 text-sm" title={f.activo ? 'Activo: se aplica a la curva' : 'Inactivo: no se aplica'}>
                  <input type="checkbox" className="h-4 w-4 accent-[#2B83B5]" checked={f.activo} disabled={!editable || guardarM.isPending}
                    onChange={() => guardarM.mutate({ id: f.id, f: { ...aNuevo(f), activo: !f.activo } })} />
                  <span className="sr-only">Activo</span>
                </label>
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="inline-flex items-center gap-1.5 rounded-full bg-fondo px-2 py-0.5 text-xs font-semibold text-tinta-700">
                      <span className="h-2 w-2 rounded-full" style={{ background: COLOR_TIPO[f.tipo] }} />{nombreTipo(ctx, f.tipo, f.subtipo)}
                    </span>
                    <b className="truncate">{f.nombre}</b>
                    {f.origen === 'IA' && <span className="pill bg-marca-100 text-marca-700" title="Propuesto por el asistente de IA y aceptado por un planner">IA</span>}
                  </div>
                  <div className="mt-0.5 text-xs text-tinta-500">
                    {describirEfecto(f)} · {f.tipo === 'PODA' ? 'por lote' : describirAlcance(f.alcance, etiquetaSector)} · {ventana(f.desde, f.hasta)} · probabilidad {num(f.probabilidad)} %
                  </div>
                  {(f.fuente || f.descripcion) && (
                    <div className="mt-0.5 line-clamp-2 text-xs text-tinta-500" title={f.descripcion}>
                      {f.fuente && <>Fuente: {f.fuente}. </>}{f.descripcion}
                    </div>
                  )}
                  <div className="mt-0.5 text-[11px] text-tinta-400">{f.usuario} · {fechaHora(f.fecha)}</div>
                </div>
                <div className="text-sm tabular-nums">
                  <div className="flex justify-between gap-2">
                    <span className={soloMueve ? 'text-tinta-700' : f.impactoKg < 0 ? 'text-red-700' : 'text-hoja-700'}>
                      {soloMueve ? `mueve ${compacto(f.kgMovidos * factor)}` : `${f.impactoKg >= 0 ? '+' : ''}${compacto(f.impactoKg * factor)}`}
                    </span>
                    <span className="text-xs text-tinta-500">{soloMueve ? 'de semana' : `${f.impactoPct > 0 ? '+' : ''}${f.impactoPct.toFixed(1)} %`}</span>
                  </div>
                  <div className="mt-1 h-1.5 rounded-full bg-fondo" aria-hidden>
                    <div className="h-1.5 rounded-full" style={{ width: `${Math.max(2, ancho)}%`, background: soloMueve ? COLOR_TIPO.PODA : f.impactoKg < 0 ? '#C4566A' : '#2F9C77' }} />
                  </div>
                  {!f.activo && <div className="mt-0.5 text-[11px] text-tinta-500">Inactivo: no suma a la curva</div>}
                </div>
                {editable && (
                  <div className="flex gap-1.5 md:justify-end">
                    <button className="btn btn-sm" onClick={() => setEdicion({ id: f.id, borrador: aNuevo(f) })}>Editar</button>
                    <button className="btn btn-sm" disabled={quitarM.isPending} onClick={() => { if (confirm(`¿Quitar el factor «${f.nombre}»?`)) quitarM.mutate(f.id) }}>Quitar</button>
                  </div>
                )}
              </li>
            )
          })}
        </ul>
      )}

      {edicion && ctx && (
        <FormFactor key={edicion.id ?? 'nuevo'} escenarioId={escenarioId} ctx={ctx} curva={curva} id={edicion.id}
          inicial={edicion.borrador} factor={factor} unidad={unidad} guardando={guardarM.isPending} error={guardarM.error}
          onCancelar={() => { setEdicion(null); guardarM.reset() }}
          onGuardar={(f) => guardarM.mutate({ id: edicion.id, f, alGuardar: edicion.alGuardar })} />
      )}
      {ctxQ.isLoading && <Cargando />}
    </section>
  )
}

function TiposMenu({ catalogo, onElegir }: { catalogo: TipoCatalogo[]; onElegir: (t: TipoCatalogo) => void }) {
  const [abierto, setAbierto] = useState(false)
  return (
    <div className="relative">
      <button className="btn-primario" aria-expanded={abierto} aria-haspopup="menu" onClick={() => setAbierto(!abierto)}>Agregar factor</button>
      {abierto && (
        <>
          <div className="fixed inset-0 z-10" onClick={() => setAbierto(false)} aria-hidden />
          <ul role="menu" className="absolute right-0 z-20 mt-1 w-80 overflow-hidden rounded-lg border border-linea bg-white py-1 shadow-lg">
            {catalogo.map((t) => (
              <li key={t.codigo} role="none">
                <button role="menuitem" className="flex w-full items-start gap-2.5 px-3 py-2 text-left hover:bg-fondo"
                  onClick={() => { setAbierto(false); onElegir(t) }}>
                  <span className="mt-1.5 h-2.5 w-2.5 flex-none rounded-full" style={{ background: COLOR_TIPO[t.codigo] }} />
                  <span><b className="text-sm">{t.nombre}</b><span className="block text-xs text-tinta-500">{t.descripcion}</span></span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  )
}

// ------------------------------------------------------------------------------------------------- formulario

function Numero({ etiqueta, valor, onChange, min, max, paso = 1, sufijo, ayuda }: {
  etiqueta: string; valor: number | undefined; onChange: (v: number) => void; min: number; max: number; paso?: number; sufijo: string; ayuda?: string
}) {
  return (
    <label className="campo">
      <span>{etiqueta}</span>
      <div className="flex items-center gap-1.5">
        <input type="number" className="input w-28 tabular-nums" min={min} max={max} step={paso} value={valor ?? 0}
          onChange={(e) => onChange(e.target.value === '' ? 0 : +e.target.value)} />
        <span className="text-sm text-tinta-500">{sufijo}</span>
      </div>
      {ayuda && <small className="text-xs text-tinta-500">{ayuda}</small>}
    </label>
  )
}

function FormFactor({ escenarioId, ctx, curva, id, inicial, factor, unidad, guardando, error, onCancelar, onGuardar }: {
  escenarioId: string; ctx: ContextoFactores; curva: CurvaApi; id?: string; inicial: NuevoFactor; factor: number; unidad: string
  guardando: boolean; error: unknown; onCancelar: () => void; onGuardar: (f: NuevoFactor) => void
}) {
  const [f, setF] = useState<NuevoFactor>(inicial)
  const tipo = ctx.catalogo.find((t) => t.codigo === f.tipo)!
  const sub = tipo.subtipos.find((s) => s.codigo === f.subtipo) ?? tipo.subtipos[0]
  const niveles = Object.keys(sub?.valores[ctx.cultivo] ?? {})
  const set = (x: Partial<NuevoFactor>) => setF((o) => ({ ...o, ...x }))
  const setPar = (k: keyof NuevoFactor['parametros'], v: number) => setF((o) => ({ ...o, parametros: { ...o.parametros, [k]: v } }))
  const aplicarPreset = (subtipo: string, intensidad: string) => {
    const s = tipo.subtipos.find((x) => x.codigo === subtipo)
    const pr = presetDe(ctx, tipo, subtipo, intensidad)
    setF((o) => ({
      ...o, subtipo, intensidad, probabilidad: o.subtipo === subtipo ? o.probabilidad : s?.probabilidad ?? o.probabilidad,
      parametros: pr ? { ...pr } : o.parametros,
      nombre: `${s?.nombre ?? tipo.nombre}${intensidad ? ` ${intensidad.toLowerCase()}` : ''}`,
    }))
  }
  const fundos = [...new Set(curva.grupos.map((g) => g.fundo))].sort()
  const variedades = [...new Set(curva.grupos.filter((g) => f.alcance.fundo === '*' || g.fundo === f.alcance.fundo).map((g) => g.variedad))].sort()
  const usaCapacidad = tipo.efectos.includes('capacidadPct')

  // vista previa: simula este factor (sin guardar) con un pequeño retraso mientras se escribe
  const [clave, setClave] = useState(JSON.stringify(f))
  useEffect(() => { const t = setTimeout(() => setClave(JSON.stringify(f)), 400); return () => clearTimeout(t) }, [f])
  const simQ = useQuery({
    queryKey: ['factores-sim', escenarioId, id, clave],
    queryFn: () => post<SimulacionFactores>(`${P}/escenarios/${escenarioId}/factores/simular`, { factores: [JSON.parse(clave)], excluir: id ?? null }),
    placeholderData: (x) => x,
  })
  const sim = simQ.data
  const imp = sim?.impactos[0]

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-tinta-900/30" role="dialog" aria-modal="true" aria-labelledby="titulo-form-factor"
      onKeyDown={(e) => e.key === 'Escape' && onCancelar()}>
      <div className="flex h-full w-full max-w-3xl flex-col bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-linea px-5 py-3">
          <h2 id="titulo-form-factor" className="flex items-center gap-2 text-lg font-semibold">
            <span className="h-3 w-3 rounded-full" style={{ background: COLOR_TIPO[f.tipo] }} />
            {id ? 'Editar factor' : 'Nuevo factor'} · {tipo.nombre}
            {f.origen === 'IA' && <span className="pill bg-marca-100 text-marca-700">Propuesto por IA</span>}
          </h2>
          <button className="btn btn-sm" onClick={onCancelar}>Cerrar</button>
        </div>
        <div className="flex-1 space-y-4 overflow-y-auto px-5 py-4">
          <p className="text-sm text-tinta-500">{tipo.descripcion}</p>
          {tipo.subtipos.length > 1 && (
            <div className="flex flex-wrap gap-4">
              <label className="campo"><span>Subtipo</span>
                <select className="input" value={f.subtipo} onChange={(e) => {
                  const nv = Object.keys(tipo.subtipos.find((s) => s.codigo === e.target.value)?.valores[ctx.cultivo] ?? {})
                  aplicarPreset(e.target.value, nv.includes(f.intensidad) ? f.intensidad : nv[Math.min(1, nv.length - 1)] ?? '')
                }}>
                  {tipo.subtipos.map((s) => <option key={s.codigo} value={s.codigo}>{s.nombre}</option>)}
                </select>
              </label>
              {sub?.descripcion && <p className="self-end pb-2 text-xs text-tinta-500">{sub.descripcion}</p>}
            </div>
          )}
          {niveles.length > 0 && (
            <div className="campo">
              <span>Intensidad (carga valores de referencia)</span>
              <Segmentos etiqueta="Intensidad" valor={f.intensidad} onChange={(v) => aplicarPreset(f.subtipo, v)}
                opciones={niveles.map((n) => ({ v: n, t: n.charAt(0) + n.slice(1).toLowerCase() }))} />
            </div>
          )}

          <label className="campo"><span>Nombre</span>
            <input className="input" maxLength={150} value={f.nombre} onChange={(e) => set({ nombre: e.target.value })} />
          </label>

          {f.tipo === 'PODA' ? (
            <EditorPoda ctx={ctx} subtipo={f.subtipo} etiquetaSector={curva.campania.etiquetaSector} parametros={f.parametros}
              onChange={(p) => set({ parametros: p })} />
          ) : (
            <>
              <div className="grid gap-4 sm:grid-cols-2">
                <label className="campo"><span>Fundo</span>
                  <select className="input" value={f.alcance.fundo} onChange={(e) => set({ alcance: { ...f.alcance, fundo: e.target.value, variedad: '*' } })}>
                    <option value="*">Todos</option>{fundos.map((x) => <option key={x}>{x}</option>)}
                  </select>
                </label>
                <label className="campo"><span>Variedad</span>
                  <select className="input" value={f.alcance.variedad} onChange={(e) => set({ alcance: { ...f.alcance, variedad: e.target.value } })}>
                    <option value="*">Todas</option>{variedades.map((x) => <option key={x}>{x}</option>)}
                  </select>
                </label>
                <label className="campo"><span>Desde {usaCapacidad ? '' : '(opcional)'}</span>
                  <input type="date" className="input" value={f.desde ?? ''} min={curva.campania.fechaInicio} max={curva.campania.fechaFin}
                    onChange={(e) => set({ desde: e.target.value || null })} />
                </label>
                <label className="campo"><span>Hasta {usaCapacidad ? '' : '(opcional)'}</span>
                  <input type="date" className="input" value={f.hasta ?? ''} min={f.desde ?? curva.campania.fechaInicio} max={curva.campania.fechaFin}
                    onChange={(e) => set({ hasta: e.target.value || null })} />
                </label>
              </div>
              <p className="-mt-2 text-xs text-tinta-500">
                {usaCapacidad ? 'Los días entre «desde» y «hasta» son los que no se cosecha completo; las semanas que coinciden en parte reciben el efecto en proporción.'
                  : 'Sin fechas, el cambio de volumen aplica a toda la campaña. El desplazamiento de días siempre mueve la curva completa de los lotes.'}
              </p>
              <div className="flex flex-wrap gap-5 rounded-lg bg-fondo p-3">
                {tipo.efectos.includes('dias') && <Numero etiqueta="Mover cosecha" valor={f.parametros.dias} onChange={(v) => setPar('dias', v)} min={-60} max={60} sufijo="días" ayuda="Negativo adelanta, positivo retrasa." />}
                {tipo.efectos.includes('volumenPct') && <Numero etiqueta="Volumen" valor={f.parametros.volumenPct} onChange={(v) => setPar('volumenPct', v)} min={-90} max={50} paso={0.5} sufijo="%" ayuda="En las semanas de la ventana." />}
                {usaCapacidad && <>
                  <Numero etiqueta="Cosecha que no se hace" valor={f.parametros.capacidadPct} onChange={(v) => setPar('capacidadPct', v)} min={0} max={100} sufijo="%" />
                  <Numero etiqueta="Se recupera después" valor={f.parametros.recuperaPct} onChange={(v) => setPar('recuperaPct', v)} min={0} max={100} sufijo="%" ayuda="El resto se pierde." />
                  <Numero etiqueta="En" valor={f.parametros.semanasRecuperacion} onChange={(v) => setPar('semanasRecuperacion', Math.round(v))} min={0} max={8} sufijo="semanas" />
                </>}
              </div>
            </>
          )}

          <div className="campo">
            <span>Probabilidad de que ocurra: <b className="tabular-nums">{num(f.probabilidad)} %</b></span>
            <input type="range" min={0} max={100} step={5} value={f.probabilidad} className="accent-[#2B83B5]" aria-label="Probabilidad"
              onChange={(e) => set({ probabilidad: +e.target.value })} />
            <small className="text-xs text-tinta-500">El efecto se multiplica por la probabilidad (valor esperado). Usa 100 % para el escenario de estrés o si ya ocurrió.</small>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="campo"><span>Fuente</span>
              <input className="input" maxLength={300} value={f.fuente} placeholder="Comunicado ENFEN N.° …, SENAMHI, gerencia de campo…" onChange={(e) => set({ fuente: e.target.value })} />
            </label>
            <label className="campo"><span>Comentario</span>
              <input className="input" maxLength={1000} value={f.descripcion} onChange={(e) => set({ descripcion: e.target.value })} />
            </label>
          </div>

          <div className="rounded-lg border border-linea p-3">
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <h3 className="text-sm font-semibold">Vista previa</h3>
              {imp && (
                <span className="text-sm tabular-nums">
                  {Math.abs(imp.impactoKg) < 1 && imp.kgMovidos > 0
                    ? <>Mueve <b>{num(imp.kgMovidos * factor)}</b> {unidad} de semana, sin cambiar el total</>
                    : <>Efecto <b className={imp.impactoKg < 0 ? 'text-red-700' : 'text-hoja-700'}>{imp.impactoKg >= 0 ? '+' : ''}{num(imp.impactoKg * factor)}</b> {unidad} ({imp.impactoPct > 0 ? '+' : ''}{imp.impactoPct.toFixed(2)} %)</>}
                </span>
              )}
              {simQ.isFetching && <span className="text-xs text-tinta-500">Calculando…</span>}
            </div>
            {sim?.errores.map((e) => <p key={e} className="mt-1 text-sm text-ambar-700">{e.replace(/^Propuesta 1: /, '')}</p>)}
            {sim && <MiniCurva sim={sim} factor={factor} unidad={unidad} base={id ? 'Sin este factor' : 'Actual'} con={id ? 'Con el cambio' : 'Con este factor'} />}
          </div>
          <MensajeError error={error} />
        </div>
        <div className="flex items-center justify-end gap-2 border-t border-linea px-5 py-3">
          <button className="btn" onClick={onCancelar}>Cancelar</button>
          <button className="btn-primario" disabled={guardando || !!sim?.errores.length} onClick={() => onGuardar(f)}>
            {guardando ? 'Guardando…' : id ? 'Guardar cambios' : 'Agregar al escenario'}
          </button>
        </div>
      </div>
    </div>
  )
}

/** Curva total antes y después, recortada a las semanas con volumen. */
function MiniCurva({ sim, factor, unidad, base, con, alto = 220 }: { sim: SimulacionFactores; factor: number; unidad: string; base: string; con: string; alto?: number }) {
  let lo = sim.semanas.length, hi = -1
  sim.actual.forEach((v, i) => { if (v > 0.5 || sim.propuesta[i] > 0.5) { lo = Math.min(lo, i); hi = Math.max(hi, i) } })
  if (hi < 0) return null
  lo = Math.max(0, lo - 1)
  hi = Math.min(sim.semanas.length - 1, hi + 1)
  const s = sim.semanas.slice(lo, hi + 1)
  return (
    <div className="mt-2">
      <div className="flex gap-4 text-xs">
        <span className="inline-flex items-center gap-1.5"><span className="h-2.5 w-5 rounded-sm opacity-60" style={{ background: COLOR_ACTUAL }} />{base}</span>
        <span className="inline-flex items-center gap-1.5"><span className="h-[3px] w-5 rounded" style={{ background: COLOR_CON }} />{con}</span>
      </div>
      <Curva etiquetas={s.map((x) => `S${semanaIso(x)}`)} detalle={s.map((x) => `Semana ${semanaIso(x)} · ${fecha(x)}`)} unidad={unidad} editable={false}
        etiquetasPico={false} alto={alto}
        series={[
          { id: 'base', nombre: base, color: COLOR_ACTUAL, area: true, valores: sim.actual.slice(lo, hi + 1).map((v) => v * factor) },
          { id: 'con', nombre: con, color: COLOR_CON, valores: sim.propuesta.slice(lo, hi + 1).map((v) => v * factor) },
        ]} />
    </div>
  )
}

/** Días entre dos fechas ISO. */
function dias(a: string, b: string) {
  return Math.round((Date.parse(`${b}T00:00:00Z`) - Date.parse(`${a}T00:00:00Z`)) / 86400000)
}
function sumarDias(a: string, d: number) {
  const x = new Date(`${a}T00:00:00Z`)
  x.setUTCDate(x.getUTCDate() + d)
  return x.toISOString().slice(0, 10)
}

function EditorPoda({ ctx, subtipo, etiquetaSector, parametros, onChange }: {
  ctx: ContextoFactores; subtipo: string; etiquetaSector: string; parametros: NuevoFactor['parametros']; onChange: (p: NuevoFactor['parametros']) => void
}) {
  const [fundo, setFundo] = useState('*')
  const [sector, setSector] = useState('*')
  const [masivo, setMasivo] = useState(7)
  const campo: 'poda' | 'cianamida' = subtipo === 'CIANAMIDA' ? 'cianamida' : 'poda'
  const lotes = parametros.lotes ?? {}
  const fechas = parametros.fechas ?? {}
  const fundos = [...new Set(ctx.lotes.map((l) => l.fundo))]
  const sectores = [...new Set(ctx.lotes.filter((l) => fundo === '*' || l.fundo === fundo).map((l) => l.sector))]
  const visibles = ctx.lotes.filter((l) => (fundo === '*' || l.fundo === fundo) && (sector === '*' || l.sector === sector))
  const fijar = (cambios: { l: LoteFactor; d: number | null; nueva?: string }[]) => {
    const lo = { ...lotes }, fe = { ...fechas }
    for (const { l, d, nueva } of cambios) {
      if (!d) { delete lo[l.id]; delete fe[l.id] } else {
        lo[l.id] = d
        const actual = l[campo]
        if (nueva) fe[l.id] = nueva
        else if (actual) fe[l.id] = sumarDias(actual, d)
        else delete fe[l.id]
      }
    }
    onChange({ ...parametros, lotes: lo, fechas: fe })
  }
  const elegidos = Object.keys(lotes).length
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-3">
        <label className="campo"><span>Fundo</span>
          <select className="input" value={fundo} onChange={(e) => { setFundo(e.target.value); setSector('*') }}>
            <option value="*">Todos</option>{fundos.map((x) => <option key={x}>{x}</option>)}
          </select>
        </label>
        <label className="campo"><span>{etiquetaSector}</span>
          <select className="input" value={sector} onChange={(e) => setSector(e.target.value)}>
            <option value="*">Todos</option>{sectores.map((x) => <option key={x}>{x}</option>)}
          </select>
        </label>
        <div className="campo"><span>Mover los {visibles.length} lotes filtrados</span>
          <div className="flex items-center gap-1.5">
            <input type="number" className="input w-20" min={-90} max={90} value={masivo} onChange={(e) => setMasivo(+e.target.value)} aria-label="Días para los lotes filtrados" />
            <span className="text-sm text-tinta-500">días</span>
            <button type="button" className="btn btn-sm" onClick={() => fijar(visibles.map((l) => ({ l, d: masivo })))}>Aplicar</button>
            <button type="button" className="btn btn-sm" onClick={() => fijar(visibles.map((l) => ({ l, d: null })))}>Limpiar</button>
          </div>
        </div>
      </div>
      <p className="text-xs text-tinta-500">
        Escribe la nueva fecha de {campo} o los días de cambio. La curva de cada lote se mueve los mismos días (positivo retrasa). {elegidos} lote{elegidos === 1 ? '' : 's'} con cambio.
      </p>
      <div className="max-h-80 overflow-auto rounded-lg border border-linea">
        <table className="tabla">
          <thead><tr><th>Lote</th><th>Variedad</th><th>{campo === 'poda' ? 'Poda actual' : 'Cianamida actual'}</th><th>Nueva fecha</th><th className="text-right">Días</th><th className="text-right">Kg</th></tr></thead>
          <tbody>
            {visibles.map((l) => {
              const d = lotes[l.id] ?? 0
              const actual = l[campo]
              return (
                <tr key={l.id} className={d ? 'bg-hoja-50' : ''}>
                  <td><b>{l.lote}</b> <span className="text-xs text-tinta-500">{l.fundo} · {l.sector}</span></td>
                  <td className="text-xs">{l.variedad}</td>
                  <td className="whitespace-nowrap text-xs">{actual ? fecha(actual) : 'Sin fecha'}</td>
                  <td>
                    {actual
                      ? <input type="date" className="input py-1 text-sm" value={fechas[l.id] ?? (d ? sumarDias(actual, d) : '')} aria-label={`Nueva fecha de ${l.lote}`}
                          onChange={(e) => fijar([{ l, d: e.target.value ? dias(actual, e.target.value) : null, nueva: e.target.value }])} />
                      : <span className="text-xs text-tinta-400">usa días</span>}
                  </td>
                  <td className="text-right">
                    <input type="number" className="input w-20 py-1 text-right text-sm" min={-90} max={90} value={d || ''} placeholder="0" aria-label={`Días de cambio de ${l.lote}`}
                      onChange={(e) => fijar([{ l, d: e.target.value === '' ? null : +e.target.value }])} />
                  </td>
                  <td className="text-right text-xs tabular-nums">{compacto(l.kg)}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </div>
  )
}

// ------------------------------------------------------------------------------------------------- asistente IA

const EJEMPLO = 'Ej.: El ENFEN mantiene alerta de El Niño costero débil hasta marzo; se anuncia un paro agrario del 15 al 17 de diciembre en la zona; vamos a atrasar 10 días la poda de los lotes PI01 a PI05.'

function PanelIa({ escenarioId, ctx, editable, factor, unidad, etiquetaSector, guardando, existentes, onAgregar, onRevisar }: {
  escenarioId: string; ctx: ContextoFactores; editable: boolean; factor: number; unidad: string; etiquetaSector: string; guardando: boolean
  existentes: FactorServidor[]
  onAgregar: (f: NuevoFactor, alGuardar: () => void) => void; onRevisar: (f: NuevoFactor, alGuardar: () => void) => void
}) {
  const qc = useQueryClient()
  const [consulta, setConsulta] = useState('')
  const [web, setWeb] = useState(ctx.ia.busquedaWeb)
  const [r, setR] = useState<SugerenciaIa | null>(null)
  // agregadas en esta sesión y descartadas, por índice de propuesta; se reinician al cambiar de respuesta
  const [agregadas, setAgregadas] = useState<Set<number>>(new Set())
  const [descartadas, setDescartadas] = useState<Set<number>>(new Set())
  const [verDescartadas, setVerDescartadas] = useState(false)
  const mostrar = (x: SugerenciaIa) => { setR(x); setAgregadas(new Set()); setDescartadas(new Set()); setVerDescartadas(false) }
  const con = (s: Set<number>, i: number, si: boolean) => { const n = new Set(s); if (si) n.add(i); else n.delete(i); return n }
  const histQ = useQuery({ queryKey: ['ia-historial', escenarioId], queryFn: () => get<ConsultaIaHistorial[]>(`${P}/escenarios/${escenarioId}/factores/ia`) })
  const iaM = useMutation({
    mutationFn: (avanzado: boolean) => post<SugerenciaIa>(`${P}/escenarios/${escenarioId}/factores/ia`, { consulta, busquedaWeb: web, avanzado }),
    onSuccess: mostrar,
    onSettled: () => qc.invalidateQueries({ queryKey: ['ia-historial', escenarioId] }),
  })
  const abrirM = useMutation({
    mutationFn: (h: ConsultaIaHistorial) => get<SugerenciaIa & { consulta: string }>(`${P}/escenarios/${escenarioId}/factores/ia/${h.id}`),
    onSuccess: (x) => { mostrar(x); setConsulta(x.consulta ?? '') },
  })
  // una propuesta ya quedó en el escenario si hay un factor de esa misma consulta con el mismo nombre
  const yaAgregada = (i: number, p: PropuestaIa) =>
    agregadas.has(i) || (!!r && existentes.some((e) => e.sugerenciaId === r.sugerenciaId && e.nombre === p.factor.nombre))
  const pidiendoOpus = iaM.isPending && iaM.variables === true
  return (
    <div className="space-y-3 border-b border-linea bg-marca-50/60 px-4 py-4">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="text-sm font-semibold">Asistente de IA</h3>
        <span className="text-xs text-tinta-500">{ctx.ia.habilitada ? `Modelo ${ctx.ia.modelo} · escala a ${ctx.ia.modeloAvanzado}` : 'No configurado'}</span>
      </div>
      {!ctx.ia.habilitada ? (
        <Aviso>
          El asistente de IA no está configurado en este ambiente. Para activarlo, define <code>ANTHROPIC_API_KEY</code> en el entorno del servicio de proyecciones
          (en local, en el archivo <code>.env</code>) y reinícialo. Mientras tanto puedes agregar factores con los valores de referencia del catálogo.
        </Aviso>
      ) : !editable ? (
        <Aviso tono="uva">El asistente propone factores para escenarios validados y lo usan los planners. Aquí puedes revisar las consultas hechas.</Aviso>
      ) : (
        <>
          <p className="text-sm text-tinta-700">
            Describe lo que sabes (clima, El Niño, huelgas, cambios de poda, plagas, agua…) o deja el cuadro vacío para que proponga los riesgos más relevantes
            de la campaña. Propone factores con valores y probabilidad; tú decides cuáles agregar.
          </p>
          <textarea className="input min-h-[96px] w-full" value={consulta} placeholder={EJEMPLO} onChange={(e) => setConsulta(e.target.value)} />
          <div className="flex flex-wrap items-center justify-between gap-3">
            {ctx.ia.busquedaWeb && (
              <label className="flex items-center gap-2 text-sm">
                <input type="checkbox" className="h-4 w-4 accent-[#2B83B5]" checked={web} onChange={(e) => setWeb(e.target.checked)} />
                Buscar información actual en la web (ENFEN, SENAMHI, paros, puertos)
              </label>
            )}
            <button className="btn-primario" disabled={iaM.isPending} onClick={() => iaM.mutate(false)}>
              {iaM.isPending && !pidiendoOpus ? 'Analizando…' : 'Pedir propuestas'}
            </button>
          </div>
          <p className="text-xs text-tinta-500">
            Se envía a Claude (Anthropic) el resumen del escenario: fundos, lotes, variedades, fechas de poda, la curva semanal y los factores actuales.
            No se envían datos de personas. Cada consulta queda registrada.{iaM.isPending && ' Puede tardar hasta un minuto, más si busca en la web.'}
          </p>
        </>
      )}
      <MensajeError error={iaM.error ?? abrirM.error} />

      {r && (
        <div className="space-y-3 rounded-lg border border-linea bg-white p-3">
          <p className="text-sm">{r.resumen}</p>
          {r.propuestas.length > 0 && (
            <MiniCurva sim={r.simulacion} factor={factor} unidad={unidad} base="Actual" con="Con todas las propuestas" alto={200} />
          )}
          {r.propuestas.length === 0 && <p className="text-sm text-tinta-500">El asistente no propuso factores para esta consulta.</p>}
          <ul className="space-y-2">
            {r.propuestas.map((p, i) => descartadas.has(i) && !verDescartadas ? null : (
              <TarjetaPropuesta key={`${r.sugerenciaId}-${i}`} p={p} ctx={ctx} factor={factor} unidad={unidad} etiquetaSector={etiquetaSector}
                guardando={guardando} editable={editable} agregada={yaAgregada(i, p)} descartada={descartadas.has(i)}
                onAgregar={() => onAgregar(p.factor, () => setAgregadas((s) => con(s, i, true)))}
                onRevisar={() => onRevisar(p.factor, () => setAgregadas((s) => con(s, i, true)))}
                onDescartar={() => setDescartadas((s) => con(s, i, !s.has(i)))} />
            ))}
          </ul>
          {descartadas.size > 0 && (
            <button className="text-sm font-semibold text-marca-700 hover:underline" onClick={() => setVerDescartadas((v) => !v)}>
              {verDescartadas ? 'Ocultar descartadas' : `Ver descartadas (${descartadas.size})`}
            </button>
          )}
          {(r.supuestos.length > 0 || r.riesgosNoModelados.length > 0) && (
            <div className="grid gap-3 text-sm sm:grid-cols-2">
              {r.supuestos.length > 0 && <div><h4 className="eyebrow mb-1">Supuestos</h4><ul className="list-disc space-y-0.5 pl-5 text-tinta-700">{r.supuestos.map((s) => <li key={s}>{s}</li>)}</ul></div>}
              {r.riesgosNoModelados.length > 0 && <div><h4 className="eyebrow mb-1">Riesgos que no se modelan</h4><ul className="list-disc space-y-0.5 pl-5 text-tinta-700">{r.riesgosNoModelados.map((s) => <li key={s}>{s}</li>)}</ul></div>}
            </div>
          )}
          {r.investigacion && (
            <details className="text-sm">
              <summary className="cursor-pointer font-semibold text-marca-700">Lo que encontró en la web</summary>
              <div className="mt-2 whitespace-pre-wrap text-tinta-700">{r.investigacion}</div>
            </details>
          )}
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-linea pt-2">
            <p className="text-[11px] text-tinta-400">Modelo {r.modelo}. Las propuestas son de apoyo: revisa valores y fuentes antes de agregarlas.</p>
            {!r.avanzado && editable && (
              <button className="btn btn-sm" disabled={pidiendoOpus} title="Repite la misma consulta con un modelo más capaz y más costoso"
                onClick={() => iaM.mutate(true)}>
                {pidiendoOpus ? 'Consultando a Opus…' : '¿No te convence? Pedir a Opus'}
              </button>
            )}
          </div>
        </div>
      )}

      {!!histQ.data?.length && (
        <details className="text-sm">
          <summary className="cursor-pointer text-tinta-700">Consultas anteriores ({histQ.data.length})</summary>
          <ul className="mt-2 divide-y divide-linea rounded-lg border border-linea bg-white">
            {histQ.data.map((h) => (
              <li key={h.id} className="px-3 py-2">
                <div className="flex justify-between gap-2 text-xs text-tinta-500">
                  <span>{h.usuario} · {fechaHora(h.fecha)}{h.busquedaWeb ? ' · con búsqueda web' : ''}</span>
                  <span className={h.estado === 'OK' ? 'text-hoja-700' : 'text-red-700'}>{h.estado === 'OK' ? 'Respondida' : h.estado === 'RECHAZADA' ? 'Rechazada' : 'Error'}</span>
                </div>
                <div className="line-clamp-2">{h.consulta || <i className="text-tinta-500">Sin texto: riesgos de la campaña</i>}</div>
                {h.resumen && <div className="line-clamp-2 text-xs text-tinta-500">{h.resumen}</div>}
                {h.estado === 'OK' && (
                  r?.sugerenciaId === h.id
                    ? <div className="mt-1 text-xs font-semibold text-hoja-700">Abierta arriba</div>
                    : <button className="btn btn-sm mt-1" disabled={abrirM.isPending} onClick={() => abrirM.mutate(h)}>
                        {abrirM.isPending && abrirM.variables?.id === h.id ? 'Abriendo…' : 'Ver propuestas'}
                      </button>
                )}
              </li>
            ))}
          </ul>
        </details>
      )}
    </div>
  )
}

function TarjetaPropuesta({ p, ctx, factor, unidad, etiquetaSector, guardando, editable, agregada, descartada, onAgregar, onRevisar, onDescartar }: {
  p: PropuestaIa; ctx: ContextoFactores; factor: number; unidad: string; etiquetaSector: string; guardando: boolean
  editable: boolean; agregada: boolean; descartada: boolean
  onAgregar: () => void; onRevisar: () => void; onDescartar: () => void
}) {
  const f = p.factor
  const soloMueve = Math.abs(p.impactoKg ?? 0) < 1 && (p.kgMovidos ?? 0) > 0
  const conf = { ALTA: 'bg-hoja-100 text-hoja-700', MEDIA: 'bg-ambar-100 text-ambar-700', BAJA: 'bg-gray-100 text-tinta-500' }[p.confianza] ?? 'bg-gray-100'
  return (
    <li className={`rounded-lg border p-3 ${agregada ? 'border-hoja-100 bg-hoja-50/50' : 'border-linea'} ${descartada ? 'opacity-60' : ''}`}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-fondo px-2 py-0.5 text-xs font-semibold text-tinta-700">
              <span className="h-2 w-2 rounded-full" style={{ background: COLOR_TIPO[f.tipo] ?? '#8A95A1' }} />{nombreTipo(ctx, f.tipo, f.subtipo)}
            </span>
            <b>{f.nombre}</b>
            <span className={`pill ${conf}`}>Confianza {p.confianza?.toLowerCase()}</span>
            {agregada && <span className="pill bg-hoja-100 text-hoja-700">Agregada al escenario</span>}
            {descartada && <span className="pill bg-gray-100 text-tinta-500">Descartada</span>}
          </div>
          <div className="mt-0.5 text-xs text-tinta-500">
            {describirEfecto(f)} · {f.tipo === 'PODA' ? 'por lote' : describirAlcance(f.alcance, etiquetaSector)} · {ventana(f.desde, f.hasta)} · probabilidad {num(f.probabilidad)} %
          </div>
        </div>
        {p.impactoKg !== undefined && (
          <div className="text-right text-sm tabular-nums">
            {soloMueve
              ? <>mueve <b>{compacto((p.kgMovidos ?? 0) * factor)}</b> <span className="text-xs text-tinta-500">{unidad} de semana</span></>
              : <><b className={p.impactoKg < 0 ? 'text-red-700' : 'text-hoja-700'}>{p.impactoKg >= 0 ? '+' : ''}{compacto(p.impactoKg * factor)}</b> <span className="text-xs text-tinta-500">{unidad} · {(p.impactoPct ?? 0).toFixed(1)} %</span></>}
          </div>
        )}
      </div>
      <p className="mt-1.5 text-sm text-tinta-700">{p.justificacion}</p>
      {f.fuente && <p className="text-xs text-tinta-500">Fuente: {f.fuente}</p>}
      {p.avisos.map((a) => <p key={a} className="text-xs text-ambar-700">{a}</p>)}
      {editable && (
        <div className="mt-2 flex flex-wrap items-center gap-2">
          {descartada ? (
            <button className="btn btn-sm" onClick={onDescartar}>Restaurar</button>
          ) : agregada ? (
            <>
              <span className="text-xs text-tinta-500">Para cambiarla, usa Editar en la lista de factores.</span>
              <button className="btn btn-sm" onClick={onRevisar} title="Agrega otro factor a partir de esta propuesta">Agregar otra versión</button>
            </>
          ) : (
            <>
              <button className="btn-primario btn-sm" disabled={p.invalida || guardando} onClick={onAgregar}>Agregar</button>
              <button className="btn btn-sm" onClick={onRevisar}>Revisar y ajustar</button>
              <button className="btn btn-sm" onClick={onDescartar}>Descartar</button>
            </>
          )}
        </div>
      )}
    </li>
  )
}
