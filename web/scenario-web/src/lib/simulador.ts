/**
 * Vista previa del simulador sobre grupos (fundo × sector × variedad × año).
 * Replica el algoritmo de pe.vanguard.scn.proyecciones.dominio.Simulador (que trabaja por lote).
 * La curva que se publica siempre la calcula el backend; esto solo da respuesta instantánea.
 */
import type { Grupo } from './api'

export interface Filtro {
  fundo: string
  sector: string
  variedad: string
  anio: string
}

export const TODO: Filtro = { fundo: '*', sector: '*', variedad: '*', anio: '*' }

export interface Ajuste {
  tipo: 'DESPLAZAMIENTO' | 'ESCALA' | 'PUNTO' | 'RESTABLECER'
  filtro: Filtro
  semana: number
  valor: number
}

export interface EstadoGrupo {
  g: Grupo
  dias: number
  escala: number
  delta: number[]
}

export function cumple(f: Filtro, g: Pick<Grupo, 'fundo' | 'sector' | 'variedad' | 'anio'>): boolean {
  return (
    (f.fundo === '*' || f.fundo === g.fundo) &&
    (f.sector === '*' || f.sector === g.sector) &&
    (f.variedad === '*' || f.variedad === g.variedad) &&
    (f.anio === '*' || String(g.anio) === f.anio)
  )
}

export function desplazar(a: number[], dias: number): number[] {
  if (!dias) return a.slice()
  const s = dias / 7
  const k = Math.floor(s)
  const fr = s - k
  const n = a.length
  const out = new Array(n).fill(0)
  for (let j = 0; j < n; j++) {
    if (!a[j]) continue
    const p = Math.min(n - 1, Math.max(0, j + k))
    const q = Math.min(n - 1, Math.max(0, j + k + 1))
    out[p] += a[j] * (1 - fr)
    out[q] += a[j] * fr
  }
  return out
}

/** Curva del grupo con los ajustes locales; suma el aporte de los factores externos que ya calculó el servidor. */
export function valores(e: EstadoGrupo): number[] {
  const fx = e.g.factores
  return desplazar(e.g.original, e.dias).map((x, i) => Math.max(0, Math.max(0, x * e.escala + e.delta[i]) + (fx?.[i] ?? 0)))
}

export function aplicar(grupos: Grupo[], ajustes: Ajuste[]): EstadoGrupo[] {
  const est = grupos.map((g) => ({ g, dias: 0, escala: 1, delta: new Array(g.original.length).fill(0) }))
  for (const aj of ajustes) {
    const m = est.filter((e) => cumple(aj.filtro, e.g))
    if (aj.tipo === 'DESPLAZAMIENTO') m.forEach((e) => (e.dias = Math.round(aj.valor)))
    else if (aj.tipo === 'ESCALA') m.forEach((e) => (e.escala = aj.valor))
    else if (aj.tipo === 'RESTABLECER')
      m.forEach((e) => {
        e.dias = 0
        e.escala = 1
        e.delta.fill(0)
      })
    else if (aj.tipo === 'PUNTO' && m.length && aj.semana >= 0) {
      const cur = m.map((e) => valores(e)[aj.semana])
      const total = cur.reduce((x, y) => x + y, 0)
      const lotes = m.reduce((x, e) => x + e.g.lotes, 0)
      const diff = Math.max(0, aj.valor) - total
      m.forEach((e, i) => {
        const share = total > 0 ? cur[i] / total : e.g.lotes / lotes
        e.delta[aj.semana] += diff * share
      })
    }
  }
  return est
}

export function sumar(est: EstadoGrupo[], f: Filtro, n: number, usarServidor: boolean): number[] {
  const out = new Array(n).fill(0)
  for (const e of est) {
    if (!cumple(f, e.g)) continue
    const v = usarServidor ? e.g.ajustado : valores(e)
    for (let i = 0; i < n; i++) out[i] += v[i] ?? 0
  }
  return out
}
