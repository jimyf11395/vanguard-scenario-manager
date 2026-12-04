import { useEffect, useRef } from 'react'
import * as echarts from 'echarts'
import { compacto, num } from '../lib/formato'

export interface SerieBarra { nombre: string; color: string; valores: number[] }

/** Paleta de labores: las cuatro validadas de la curva y tres más con el mismo peso visual. */
export const COLORES_LABOR = ['#2B83B5', '#E08A3C', '#8E5FA8', '#2F9C77', '#C4566A', '#6B7A8F', '#B8962E', '#4FA3A5']

/** Barras semanales apiladas (una serie por labor). */
export default function BarrasApiladas({ etiquetas, detalle, series, unidad, alto = 340 }: {
  etiquetas: string[]; detalle: string[]; series: SerieBarra[]; unidad: string; alto?: number
}) {
  const div = useRef<HTMLDivElement>(null)
  const chart = useRef<echarts.ECharts | null>(null)

  useEffect(() => {
    if (!div.current) return
    const c = echarts.init(div.current, undefined, { renderer: 'svg' })
    chart.current = c
    const ro = new ResizeObserver(() => c.resize())
    ro.observe(div.current)
    return () => { ro.disconnect(); c.dispose(); chart.current = null }
  }, [])

  useEffect(() => {
    chart.current?.setOption({
      animationDuration: 250,
      grid: { left: 8, right: 16, top: 36, bottom: 8, containLabel: true },
      legend: { top: 0, left: 0, icon: 'roundRect', itemWidth: 12, itemHeight: 8, textStyle: { color: '#3C4651', fontFamily: 'Lato', fontSize: 12 } },
      tooltip: {
        trigger: 'axis', axisPointer: { type: 'shadow' }, confine: true,
        formatter: (ps: { dataIndex: number; seriesName: string; value: number; color: string }[]) => {
          if (!ps.length) return ''
          const i = ps[0].dataIndex
          const tot = ps.reduce((a, p) => a + (p.value || 0), 0)
          const filas = ps.filter((p) => p.value).reverse()
            .map((p) => `<div style="display:flex;gap:12px;justify-content:space-between"><span><span style="display:inline-block;width:8px;height:8px;border-radius:2px;background:${p.color};margin-right:6px"></span>${p.seriesName}</span><b>${num(p.value, 1)}</b></div>`).join('')
          return `<div style="font-family:Lato;font-size:12px;min-width:180px"><div style="margin-bottom:4px;color:#6b7280">${detalle[i] ?? etiquetas[i]}</div>${filas}<div style="border-top:1px solid #e5e7eb;margin-top:4px;padding-top:4px;display:flex;justify-content:space-between"><span>Total</span><b>${num(tot, 1)} ${unidad.toLowerCase()}</b></div></div>`
        },
      },
      xAxis: { type: 'category', data: etiquetas, axisTick: { show: false }, axisLine: { lineStyle: { color: '#D5DEE7' } }, axisLabel: { color: '#6B7A8F', fontSize: 11 } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#EEF2F6' } }, axisLabel: { color: '#6B7A8F', fontSize: 11, formatter: (v: number) => compacto(v) } },
      series: series.map((s, k) => ({
        name: s.nombre, type: 'bar', stack: 'total', data: s.valores, barMaxWidth: 22,
        itemStyle: { color: s.color, borderRadius: k === series.length - 1 ? [3, 3, 0, 0] : 0, borderColor: '#fff', borderWidth: 0.5 },
        emphasis: { focus: 'series' },
      })),
    }, { notMerge: true })
  }, [etiquetas, detalle, series, unidad])

  return <div ref={div} style={{ height: alto }} className="w-full" role="img" aria-label={`Barras apiladas de ${unidad.toLowerCase()} por semana y labor`} />
}
