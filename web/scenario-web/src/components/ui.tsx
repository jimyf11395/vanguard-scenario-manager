import type { ReactNode } from 'react'
import { ESTADO_ESTILO, ESTADO_TEXTO } from '../lib/formato'

export function Estado({ estado }: { estado: string }) {
  return <span className={`pill ${ESTADO_ESTILO[estado] ?? 'bg-gray-100'}`}>{ESTADO_TEXTO[estado] ?? estado}</span>
}

export function MensajeError({ error }: { error: unknown }) {
  if (!error) return null
  return (
    <div role="alert" className="rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
      {error instanceof Error ? error.message : String(error)}
    </div>
  )
}

export function Aviso({ children, tono = 'ambar' }: { children: ReactNode; tono?: 'ambar' | 'uva' | 'hoja' }) {
  const c = { ambar: 'border-ambar-600 bg-ambar-50 text-ambar-700', uva: 'border-marca-500 bg-marca-50 text-marca-700', hoja: 'border-hoja-600 bg-hoja-50 text-hoja-700' }[tono]
  return <div className={`rounded-r-md border-l-[3px] px-3 py-2 text-sm ${c}`}>{children}</div>
}

export function Cargando({ texto = 'Cargando…' }: { texto?: string }) {
  return <div className="py-8 text-center text-sm text-tinta-500">{texto}</div>
}

export function Titulo({ titulo, sub, acciones }: { titulo: string; sub?: ReactNode; acciones?: ReactNode }) {
  return (
    <div className="mb-5 flex flex-wrap items-end justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-[28px] font-semibold leading-tight text-tinta-900">{titulo}</h1>
        {sub && <p className="mt-1 text-sm text-tinta-500">{sub}</p>}
      </div>
      {acciones && <div className="flex flex-wrap gap-2">{acciones}</div>}
    </div>
  )
}

export function Segmentos<T extends string>({ valor, opciones, onChange, etiqueta }: {
  valor: T; opciones: { v: T; t: string; deshabilitado?: boolean }[]; onChange: (v: T) => void; etiqueta: string
}) {
  return (
    <div role="group" aria-label={etiqueta} className="inline-flex overflow-hidden rounded-full border border-linea bg-white p-0.5">
      {opciones.map((o) => (
        <button key={o.v} type="button" disabled={o.deshabilitado} aria-pressed={valor === o.v} onClick={() => onChange(o.v)}
          className={`whitespace-nowrap rounded-full px-3.5 py-1 text-sm disabled:opacity-40 ${valor === o.v ? 'bg-marca-600 font-bold text-white' : 'text-tinta-700 hover:text-marca-700'}`}>
          {o.t}
        </button>
      ))}
    </div>
  )
}
