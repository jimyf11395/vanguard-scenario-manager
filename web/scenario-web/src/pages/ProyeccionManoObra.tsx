import { useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { descargar, get, post, MO, type DetalleMO } from '../lib/api'
import { fecha, fechaHora, num, semanaIso } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Cargando, Estado, MensajeError, Segmentos, Titulo } from '../components/ui'
import BarrasApiladas, { COLORES_LABOR } from '../components/BarrasApiladas'

/** Detalle de una proyección de mano de obra: barras por labor y semana, totales por labor y por fundo. */
export default function ProyeccionManoObra() {
  const { id } = useParams()
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['mo-proyeccion', id], queryFn: () => get<DetalleMO>(`${MO}/proyecciones/${id}`) })
  const [area, setArea] = useState('*')
  const [fundo, setFundo] = useState('*')
  const estadoM = useMutation({
    mutationFn: (estado: string) => post(`${MO}/proyecciones/${id}/estado`, { estado, comentario: '' }),
    onSuccess: () => qc.invalidateQueries({ predicate: (x) => String(x.queryKey[0]).startsWith('mo-') }),
  })

  const d = q.data
  const filas = useMemo(() => (d?.filas ?? []).filter((f) => (area === '*' || f.area === area) && (fundo === '*' || f.fundoCodigo === fundo)), [d, area, fundo])
  // primera y última semana con datos, para no dibujar meses vacíos
  const [ini, fin] = useMemo(() => {
    if (!d) return [0, 0]
    let a = d.semanas.length, b = -1
    for (const f of d.filas) f.valores.forEach((v, i) => { if (v) { a = Math.min(a, i); b = Math.max(b, i) } })
    return b < 0 ? [0, d.semanas.length - 1] : [Math.max(0, a - 1), Math.min(d.semanas.length - 1, b + 1)]
  }, [d])
  const labores = useMemo(() => {
    const m = new Map<string, { codigo: string; labor: string; area: string; unidadAvance: string; valores: number[]; lotes: Set<string> }>()
    for (const f of filas) {
      const x = m.get(f.laborId) ?? { codigo: f.codigo, labor: f.labor, area: f.area, unidadAvance: f.unidadAvance, valores: new Array(d!.semanas.length).fill(0), lotes: new Set<string>() }
      f.valores.forEach((v, i) => { x.valores[i] += v })
      if (f.lote) x.lotes.add(`${f.fundoCodigo}|${f.lote}`)
      m.set(f.laborId, x)
    }
    return [...m.values()]
  }, [filas, d])
  const colores = useMemo(() => {
    const m = new Map<string, string>()
    ;[...new Set((d?.filas ?? []).map((f) => f.codigo))].forEach((c, i) => m.set(c, COLORES_LABOR[i % COLORES_LABOR.length]))
    return m
  }, [d])
  const porFundo = useMemo(() => {
    const m = new Map<string, Map<string, number>>()
    for (const f of filas) {
      const k = f.usaLote ? f.fundo || f.fundoCodigo : f.fundoCodigo ? `Packing ${f.fundoCodigo}` : 'Packing'
      const x = m.get(k) ?? new Map<string, number>()
      x.set(f.codigo, (x.get(f.codigo) ?? 0) + f.valores.reduce((a, b) => a + b, 0))
      m.set(k, x)
    }
    return m
  }, [filas])

  if (q.isLoading) return <Cargando />
  if (!d) return <MensajeError error={q.error} />
  const p = d.proyeccion
  const u = p.unidad.toLowerCase()
  const semanas = d.semanas.slice(ini, fin + 1)
  const total = labores.reduce((a, l) => a + l.valores.reduce((x, y) => x + y, 0), 0)
  const totalSem = semanas.map((_, i) => labores.reduce((a, l) => a + l.valores[ini + i], 0))
  const pico = totalSem.reduce((b, v, i) => (v > totalSem[b] ? i : b), 0)
  const semanasActivas = totalSem.filter((v) => v > 0).length
  const areas = [...new Set(d.filas.map((f) => f.area))]
  const fundos = [...new Map(d.filas.filter((f) => f.fundoCodigo).map((f) => [f.fundoCodigo, f.fundo || f.fundoCodigo])).entries()]
  const planner = tieneRol(ROL.planificador)
  const aprobador = tieneRol(ROL.aprobador)

  return (
    <div className="space-y-5">
      <div>
        <Link to={`/mano-obra?campania=${p.campaniaId}`} className="text-sm text-marca-700 hover:underline">← Proyecciones de mano de obra</Link>
        <Titulo titulo={p.nombre}
          sub={<>{p.cultivoNombre} {p.campaniaCodigo} · {p.tipo === 'PRESUPUESTO' ? 'Presupuesto' : 'Forecast'} · corte {fecha(p.fechaCorte)}{p.nombreOrigen ? ` · «${p.nombreOrigen}»` : ''} · cargada por {p.creadoPor} el {fechaHora(p.creadoEn)}</>}
          acciones={<>
            <Estado estado={p.estado} />
            <button className="btn" onClick={() => descargar(`${MO}/proyecciones/${p.id}/exportar`, 'proyeccion_mano_obra.xlsx')}>Descargar Excel</button>
            {aprobador && p.estado === 'BORRADOR' && <button className="btn-primario" disabled={estadoM.isPending} onClick={() => estadoM.mutate('PUBLICADO')}>Publicar</button>}
            {(planner || aprobador) && p.estado !== 'ARCHIVADO' && <button className="btn" disabled={estadoM.isPending} onClick={() => estadoM.mutate('ARCHIVADO')}>Archivar</button>}
            {(planner || aprobador) && p.estado === 'PUBLICADO' && <button className="btn" disabled={estadoM.isPending} onClick={() => estadoM.mutate('BORRADOR')}>Volver a borrador</button>}
          </>} />
        <MensajeError error={estadoM.error} />
      </div>

      <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        {[
          [`Total ${u}`, num(total)],
          [`Semana pico`, totalSem[pico] ? `S${semanaIso(semanas[pico])} · ${num(totalSem[pico])}` : '—'],
          [`Promedio semanal`, semanasActivas ? num(total / semanasActivas) : '—'],
          ['Labores · lotes', `${labores.length} · ${new Set(filas.filter((f) => f.lote).map((f) => `${f.fundoCodigo}|${f.lote}`)).size}`],
        ].map(([t, x]) => (
          <div key={t} className="tarjeta px-4 py-3"><dt className="eyebrow">{t}</dt><dd className="font-titulo text-xl font-semibold text-tinta-900">{x}</dd></div>
        ))}
      </dl>

      <div className="tarjeta p-4">
        <div className="mb-3 flex flex-wrap items-end gap-4">
          <Segmentos etiqueta="Área" valor={area} onChange={setArea} opciones={[{ v: '*', t: 'Todas las áreas' }, ...areas.map((a) => ({ v: a, t: a }))]} />
          {fundos.length > 1 && (
            <label className="campo"><span>Fundo</span>
              <select className="input" value={fundo} onChange={(e) => setFundo(e.target.value)}>
                <option value="*">Todos</option>
                {fundos.map(([c, n]) => <option key={c} value={c}>{c} · {n}</option>)}
              </select>
            </label>
          )}
        </div>
        <BarrasApiladas etiquetas={semanas.map((s) => `S${semanaIso(s)}`)} detalle={semanas.map((s) => `Semana ${semanaIso(s)} · ${fecha(s)}`)}
          series={labores.map((l) => ({ nombre: l.labor, color: colores.get(l.codigo) ?? '#6B7A8F', valores: l.valores.slice(ini, fin + 1) }))} unidad={p.unidad} />
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <div className="tarjeta overflow-x-auto">
          <table className="tabla">
            <thead><tr><th>Labor</th><th>Área</th><th className="text-right">Total {u}</th><th className="text-right">Pico semanal</th><th className="text-right">Lotes</th></tr></thead>
            <tbody>
              {labores.map((l) => {
                const t = l.valores.reduce((a, b) => a + b, 0)
                const m = Math.max(...l.valores)
                return (
                  <tr key={l.codigo}>
                    <td><span className="mr-2 inline-block h-2.5 w-2.5 rounded-sm align-middle" style={{ background: colores.get(l.codigo) }} /><b>{l.labor}</b> <span className="font-mono text-xs text-tinta-500">{l.codigo}</span></td>
                    <td>{l.area}</td><td className="text-right">{num(t)}</td>
                    <td className="text-right">{num(m)} <span className="text-xs text-tinta-500">S{semanaIso(d.semanas[l.valores.indexOf(m)])}</span></td>
                    <td className="text-right">{l.lotes.size || '—'}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
        <div className="tarjeta overflow-x-auto">
          <table className="tabla">
            <thead><tr><th>Fundo</th>{labores.map((l) => <th key={l.codigo} className="text-right">{l.codigo}</th>)}<th className="text-right">Total</th></tr></thead>
            <tbody>
              {[...porFundo.entries()].map(([f, m]) => (
                <tr key={f}>
                  <td><b>{f}</b></td>
                  {labores.map((l) => <td key={l.codigo} className="text-right">{m.get(l.codigo) ? num(m.get(l.codigo)!) : '—'}</td>)}
                  <td className="text-right font-bold">{num([...m.values()].reduce((a, b) => a + b, 0))}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
