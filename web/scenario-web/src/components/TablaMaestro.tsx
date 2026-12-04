import { Fragment, useState, type ReactNode } from 'react'
import { MensajeError } from './ui'

/* eslint-disable @typescript-eslint/no-explicit-any */
const FIJA = 'sticky right-0 z-[1] shadow-[-10px_0_10px_-10px_rgba(43,51,60,0.25)]'
export type Fila = Record<string, any>
export interface Opcion { v: string; t: string }

export interface Columna<T extends Fila> {
  campo: string
  titulo: string
  tipo?: 'texto' | 'numero' | 'fecha' | 'seleccion' | 'si_no' | 'color'
  /** Opciones del dropdown; pueden depender de la fila en edición (ej. sectores del fundo elegido). */
  opciones?: (fila: T) => Opcion[]
  /** Cómo se muestra fuera de edición. Por defecto el valor o, en dropdowns, el texto de la opción. */
  mostrar?: (fila: T) => ReactNode
  /** No editable (ej. contadores). El id nunca aparece como columna editable. */
  soloLectura?: boolean
  /** Ajustes en otros campos al cambiar este (ej. al cambiar fundo, reiniciar sector). */
  alCambiar?: (fila: T, valor: any) => Partial<T>
  derecha?: boolean
  ancho?: string
  paso?: string
}

interface Props<T extends Fila> {
  filas: T[]
  columnas: Columna<T>[]
  clave: (f: T) => string
  editable: boolean
  onGuardar?: (f: T) => Promise<unknown>
  onCrear?: (f: T) => Promise<unknown>
  nuevo?: () => T
  textoNuevo?: string
  onEliminar?: (f: T) => Promise<unknown>
  /** Devuelve el motivo si no se puede eliminar (se muestra como ayuda y deshabilita el botón). */
  bloqueoEliminar?: (f: T) => string | null
  onHistorial?: (f: T) => void
  /** Botones adicionales por fila (ej. Polígono), antes de Eliminar. */
  accionesExtra?: (f: T) => ReactNode
  vacio?: string
}

function Celda<T extends Fila>({ c, fila, onChange }: { c: Columna<T>; fila: T; onChange: (v: any) => void }) {
  const v = fila[c.campo]
  const id = `${c.campo}-${String(fila.id ?? 'nuevo')}`
  const base = `input py-1 ${c.ancho ?? 'w-full min-w-[96px]'}`
  switch (c.tipo) {
    case 'numero':
      return <input id={id} aria-label={c.titulo} type="number" step={c.paso ?? 'any'} min="0" className={`${base} text-right`} value={v ?? ''}
        onChange={(e) => onChange(e.target.value === '' ? null : +e.target.value)} />
    case 'fecha':
      // 1900-01-01 es el valor por defecto del lineamiento de BD para "sin dato": se muestra vacío.
      return <input id={id} aria-label={c.titulo} type="date" className={base} value={!v || String(v).startsWith('1900') ? '' : String(v).slice(0, 10)}
        onChange={(e) => onChange(e.target.value || '1900-01-01')} />
    case 'seleccion':
      return (
        <select id={id} aria-label={c.titulo} className={base} value={v ?? ''} onChange={(e) => onChange(e.target.value)}>
          {(c.opciones?.(fila) ?? []).map((o) => <option key={o.v} value={o.v}>{o.t}</option>)}
        </select>
      )
    case 'color':
      return (
        <span className="inline-flex items-center gap-1.5">
          <input id={id} aria-label={c.titulo} type="color" className="h-8 w-10 cursor-pointer rounded border border-linea bg-white p-0.5" value={v || '#888888'} onChange={(e) => onChange(e.target.value.toUpperCase())} />
          <input aria-label={`${c.titulo} (hex)`} className="input w-24 py-1 font-mono text-xs" value={v ?? ''} placeholder="#RRGGBB" onChange={(e) => onChange(e.target.value.toUpperCase())} />
          {v && <button type="button" className="text-xs text-tinta-500 hover:text-red-700" onClick={() => onChange('')}>Quitar</button>}
        </span>
      )
    case 'si_no':
      return <input id={id} aria-label={c.titulo} type="checkbox" className="h-4 w-4 accent-marca-600" checked={!!v} onChange={(e) => onChange(e.target.checked)} />
    default:
      return <input id={id} aria-label={c.titulo} className={base} value={v ?? ''} onChange={(e) => onChange(e.target.value)} />
  }
}

function valorVisible<T extends Fila>(c: Columna<T>, f: T): ReactNode {
  if (c.mostrar) return c.mostrar(f)
  const v = f[c.campo]
  if (c.tipo === 'seleccion') return c.opciones?.(f).find((o) => o.v === v)?.t ?? '—'
  if (c.tipo === 'si_no') return v ? 'Sí' : 'No'
  if (c.tipo === 'color') return v ? <span className="inline-flex items-center gap-1.5"><span className="h-4 w-4 rounded border border-linea" style={{ background: v }} /><span className="font-mono text-xs">{v}</span></span> : '—'
  if (c.tipo === 'numero') return v == null ? '—' : Number(v).toLocaleString('es-PE', { maximumFractionDigits: 2 })
  if (c.tipo === 'fecha') return !v || String(v).startsWith('1900') ? '—' : String(v).slice(0, 10)
  return v === '' || v == null ? '—' : String(v)
}

/**
 * Tabla de maestro editable en línea. Las acciones van a la derecha como botones.
 * Eliminar pide confirmación en la misma fila (sin diálogos del navegador).
 */
export default function TablaMaestro<T extends Fila>(p: Props<T>) {
  const [editando, setEditando] = useState<string | null>(null)
  const [borrador, setBorrador] = useState<T | null>(null)
  const [confirmar, setConfirmar] = useState<string | null>(null)
  const [error, setError] = useState<{ clave: string; e: unknown } | null>(null)
  const [guardando, setGuardando] = useState(false)
  const accion = p.editable || !!p.onHistorial || !!p.accionesExtra

  const iniciar = (f: T | null, clave: string) => { setEditando(clave); setBorrador(f ? { ...f } : p.nuevo!()); setError(null); setConfirmar(null) }
  const cancelar = () => { setEditando(null); setBorrador(null); setError(null) }
  const cambiar = (c: Columna<T>, v: any) => setBorrador((b) => (b ? { ...b, [c.campo]: v, ...(c.alCambiar?.(b, v) ?? {}) } : b))
  const guardar = async () => {
    if (!borrador || !editando) return
    setGuardando(true)
    try {
      setError(null)
      if (editando === '__nuevo') await p.onCrear!(borrador)
      else await p.onGuardar!(borrador)
      cancelar()
    } catch (e) {
      setError({ clave: editando, e })
    } finally {
      setGuardando(false)
    }
  }
  const eliminar = async (f: T) => {
    try { setError(null); await p.onEliminar!(f); setConfirmar(null) } catch (e) { setError({ clave: p.clave(f), e }) }
  }
  const filaEdicion = (clave: string) => borrador && (
    <tr key={clave} className="bg-marca-50">
      {p.columnas.map((c) => (
        <td key={c.campo} className={c.derecha ? 'text-right' : ''}>
          {c.soloLectura ? <span className="text-tinta-500">{valorVisible(c, borrador)}</span> : <Celda c={c} fila={borrador} onChange={(v) => cambiar(c, v)} />}
        </td>
      ))}
      <td className={`${FIJA} whitespace-nowrap bg-marca-50`}>
        <div className="flex justify-end gap-1.5">
          <button className="btn-primario btn-sm" disabled={guardando} onClick={guardar}>{guardando ? 'Guardando…' : 'Guardar'}</button>
          <button className="btn btn-sm" onClick={cancelar}>Cancelar</button>
        </div>
      </td>
    </tr>
  )
  const filaError = (clave: string) => error?.clave === clave && (
    <tr key={`${clave}-err`}><td colSpan={p.columnas.length + 1} className="bg-red-50/40"><MensajeError error={error.e} /></td></tr>
  )

  return (
    <div className="tarjeta overflow-x-auto">
      <table className="tabla">
        <thead>
          <tr>
            {p.columnas.map((c) => <th key={c.campo}><div className={c.derecha ? 'text-right' : ''}>{c.titulo}</div></th>)}
            {(accion || p.onCrear) && (
              <th className={`${FIJA} bg-marca-50`}>
                <div className="flex justify-end">
                  {p.editable && p.onCrear && editando !== '__nuevo' && (
                    <button className="btn-primario btn-sm normal-case tracking-normal" onClick={() => iniciar(null, '__nuevo')}>{p.textoNuevo ?? 'Agregar'}</button>
                  )}
                </div>
              </th>
            )}
          </tr>
        </thead>
        <tbody>
          {editando === '__nuevo' && filaEdicion('__nuevo')}
          {filaError('__nuevo')}
          {p.filas.map((f) => {
            const k = p.clave(f)
            if (editando === k) return <Fragment key={k}>{filaEdicion(k)}{filaError(k)}</Fragment>
            const bloqueo = p.bloqueoEliminar?.(f) ?? null
            return (
              <Fragment key={k}>
                <tr className="hover:bg-marca-50/60">
                  {p.columnas.map((c) => <td key={c.campo} className={`whitespace-nowrap ${c.derecha ? 'text-right' : ''}`}>{valorVisible(c, f)}</td>)}
                  {accion && (
                    <td className={`${FIJA} whitespace-nowrap bg-white`}>
                      {confirmar === k ? (
                        <div className="flex items-center justify-end gap-1.5">
                          <span className="text-xs text-red-700">¿Eliminar?</span>
                          <button className="btn-peligro btn-sm" onClick={() => eliminar(f)}>Sí, eliminar</button>
                          <button className="btn btn-sm" onClick={() => setConfirmar(null)}>No</button>
                        </div>
                      ) : (
                        <div className="flex justify-end gap-1.5">
                          {p.editable && p.onGuardar && <button className="btn btn-sm" disabled={!!editando} onClick={() => iniciar(f, k)}>Editar</button>}
                          {p.onHistorial && <button className="btn btn-sm" onClick={() => p.onHistorial!(f)}>Historial</button>}
                          {p.accionesExtra?.(f)}
                          {p.editable && p.onEliminar && (
                            <button className="btn-peligro btn-sm" disabled={!!bloqueo || !!editando} title={bloqueo ?? undefined} onClick={() => setConfirmar(k)}>Eliminar</button>
                          )}
                        </div>
                      )}
                    </td>
                  )}
                </tr>
                {filaError(k)}
              </Fragment>
            )
          })}
        </tbody>
      </table>
      {p.filas.length === 0 && editando !== '__nuevo' && <div className="p-6 text-center text-sm text-tinta-500">{p.vacio ?? 'Sin registros.'}</div>}
    </div>
  )
}
