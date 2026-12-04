const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'set', 'oct', 'nov', 'dic']

export const num = (v: number, dec = 0) =>
  v.toLocaleString('es-PE', { minimumFractionDigits: dec, maximumFractionDigits: dec })

export const compacto = (v: number) =>
  new Intl.NumberFormat('es-PE', { notation: 'compact', maximumFractionDigits: 1 }).format(v)

export function fecha(iso: string | null | undefined, conAnio = true): string {
  if (!iso) return '—'
  const [y, m, d] = iso.slice(0, 10).split('-')
  return `${+d} ${MESES[+m - 1]}${conAnio ? ` ${y}` : ''}`
}

export function fechaHora(iso: string | null | undefined): string {
  if (!iso) return '—'
  return `${fecha(iso)} ${iso.slice(11, 16)}`
}

/** Semana ISO 8601 del lunes indicado. */
export function semanaIso(iso: string): number {
  const d = new Date(`${iso.slice(0, 10)}T00:00:00Z`)
  const dia = d.getUTCDay() || 7
  d.setUTCDate(d.getUTCDate() + 4 - dia)
  const inicioAnio = new Date(Date.UTC(d.getUTCFullYear(), 0, 1))
  return Math.ceil(((d.getTime() - inicioAnio.getTime()) / 86400000 + 1) / 7)
}

export const ESTADO_ESTILO: Record<string, string> = {
  BORRADOR: 'bg-ambar-100 text-ambar-700',
  VALIDADO: 'bg-marca-100 text-marca-700',
  PUBLICADO: 'bg-hoja-100 text-hoja-700',
  ARCHIVADO: 'bg-gray-100 text-tinta-500',
}

export const ESTADO_TEXTO: Record<string, string> = {
  BORRADOR: 'Borrador',
  VALIDADO: 'Validado',
  PUBLICADO: 'Publicado',
  ARCHIVADO: 'Archivado',
}
