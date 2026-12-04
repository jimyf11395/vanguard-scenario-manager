import { useEffect, useRef } from 'react'
import * as echarts from 'echarts'
import { compacto, num } from '../lib/formato'

export interface SerieCurva {
  id: string
  nombre: string
  color: string
  valores: (number | null)[]
  area?: boolean
}

interface Props {
  etiquetas: string[]
  detalle: string[]
  series: SerieCurva[]
  unidad: string
  editable: boolean
  onPunto?: (indice: number, valor: number) => void
  /** Etiqueta con el nombre en el pico de cada serie (se apaga cuando las curvas se superponen mucho). */
  etiquetasPico?: boolean
  alto?: number
}

function techo(v: number): number {
  if (v <= 0) return 1
  const e = Math.pow(10, Math.floor(Math.log10(v)))
  const f = v / e
  const pasos = [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]
  return (pasos.find((x) => f <= x) ?? 10) * e
}

/**
 * Curva semanal: la primera serie es el escenario (línea con área y puntos arrastrables),
 * el resto son comparaciones. Arrastrar un punto llama a onPunto al soltar.
 */
export default function Curva({ etiquetas, detalle, series, unidad, editable, onPunto, etiquetasPico = true, alto = 380 }: Props) {
  const div = useRef<HTMLDivElement>(null)
  const chart = useRef<echarts.ECharts | null>(null)
  const props = useRef({ etiquetas, detalle, series, unidad, editable, onPunto, etiquetasPico })
  props.current = { etiquetas, detalle, series, unidad, editable, onPunto, etiquetasPico }
  const arrastre = useRef<{ i: number; valor: number; yMax: number } | null>(null)

  const yMax = () => {
    if (arrastre.current) return arrastre.current.yMax
    let m = 0
    for (const s of props.current.series) for (const v of s.valores) if (v != null && v > m) m = v
    return techo(m * 1.08)
  }

  const colocarPuntos = () => {
    const c = chart.current
    const p = props.current
    if (!c) return
    const principal = p.series[0]
    if (!p.editable || !principal) {
      c.setOption({ graphic: [] }, { replaceMerge: ['graphic'] })
      return
    }
    c.setOption(
      {
        graphic: principal.valores.map((v, i) => ({
          id: `p${i}`,
          type: 'circle',
          position: c.convertToPixel({ seriesIndex: 0 }, [i, v ?? 0]),
          shape: { cx: 0, cy: 0, r: 10 },
          invisible: true,
          draggable: true,
          cursor: 'ns-resize',
          z: 100,
          ondrag(this: { x: number; y: number }) {
            const px = c.convertToPixel({ seriesIndex: 0 }, [i, 0]) as number[]
            this.x = px[0]
            if (!arrastre.current) arrastre.current = { i, valor: v ?? 0, yMax: yMax() }
            const val = Math.max(0, (c.convertFromPixel({ seriesIndex: 0 }, [px[0], this.y]) as number[])[1])
            arrastre.current.valor = val
            const datos = principal.valores.slice()
            datos[i] = val
            c.setOption({ yAxis: { max: arrastre.current.yMax }, series: [{ id: principal.id, data: datos }] })
          },
          ondragend() {
            const a = arrastre.current
            arrastre.current = null
            if (a && Math.abs(a.valor - (principal.valores[i] ?? 0)) > 0.5) props.current.onPunto?.(i, a.valor)
            else dibujar()
          },
        })),
      },
      { replaceMerge: ['graphic'] },
    )
  }

  const dibujar = () => {
    const c = chart.current
    const p = props.current
    if (!c) return
    c.setOption(
      {
        animation: false,
        grid: { left: 64, right: 24, top: 28, bottom: 36 },
        tooltip: {
          trigger: 'axis',
          axisPointer: { type: 'line', lineStyle: { color: '#8a95a1', type: 'dashed' } },
          formatter: (params: unknown) => {
            const ps = params as { dataIndex: number; seriesName: string; color: string; value: number | null }[]
            if (!ps.length) return ''
            const i = ps[0].dataIndex
            const filas = ps
              .map((x) => `<div style="display:flex;justify-content:space-between;gap:16px"><span><span style="display:inline-block;width:8px;height:8px;border-radius:50%;background:${x.color};margin-right:6px"></span>${x.seriesName}</span><b>${x.value == null ? '—' : num(x.value)}</b></div>`)
              .join('')
            const base = ps[0]?.value
            const comp = ps[1]?.value
            const delta = base != null && comp != null ? `<div style="margin-top:4px;color:#5f6b77">Δ vs ${ps[1].seriesName}: ${base - comp >= 0 ? '+' : ''}${num(base - comp)} ${p.unidad}</div>` : ''
            return `<div style="font-size:12px;min-width:200px"><div style="font-weight:600;margin-bottom:4px">${p.detalle[i]}</div>${filas}${delta}</div>`
          },
        },
        xAxis: {
          type: 'category',
          data: p.etiquetas,
          boundaryGap: false,
          axisLine: { lineStyle: { color: '#d8e1ea' } },
          axisTick: { show: false },
          axisLabel: { color: '#5f6b77', fontSize: 11 },
          name: 'semana',
          nameLocation: 'end',
          nameTextStyle: { color: '#8a95a1', fontSize: 11 },
        },
        yAxis: {
          type: 'value',
          max: yMax(),
          splitNumber: 4,
          axisLabel: { color: '#5f6b77', fontSize: 11, formatter: (v: number) => compacto(v) },
          splitLine: { lineStyle: { color: '#e5ecf4' } },
          name: p.unidad,
          nameTextStyle: { color: '#8a95a1', fontSize: 11, align: 'left' },
        },
        series: p.series.map((s, k) => ({
          id: s.id,
          name: s.nombre,
          type: 'line',
          data: s.valores,
          connectNulls: false,
          showSymbol: k === 0 && p.editable,
          symbol: 'circle',
          symbolSize: 8,
          z: k === 0 ? 5 : 3,
          lineStyle: { width: k === 0 ? 2.5 : 2, color: s.color },
          itemStyle: { color: s.color, borderColor: '#fff', borderWidth: 2 },
          areaStyle: s.area ? { color: s.color, opacity: 0.16 } : undefined,
          emphasis: { disabled: true },
          markPoint: p.etiquetasPico === false ? undefined : {
            symbol: 'circle',
            symbolSize: 1,
            data: [{ type: 'max', name: 'pico' }],
            label: { show: true, formatter: s.nombre, position: 'top', color: '#2b333c', fontSize: 11, fontWeight: 600, textBorderColor: '#fff', textBorderWidth: 3 },
            itemStyle: { color: 'transparent' },
          },
        })),
      },
      { notMerge: true },
    )
    colocarPuntos()
  }

  useEffect(() => {
    const c = echarts.init(div.current!, undefined, { renderer: 'canvas' })
    chart.current = c
    const ro = new ResizeObserver(() => {
      c.resize()
      colocarPuntos()
    })
    ro.observe(div.current!)
    return () => {
      ro.disconnect()
      c.dispose()
      chart.current = null
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (!arrastre.current) dibujar()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [etiquetas, detalle, series, unidad, editable, etiquetasPico])

  return <div ref={div} style={{ height: alto }} className="w-full" role="img" aria-label="Curva semanal del escenario frente a proyecciones anteriores" />
}
