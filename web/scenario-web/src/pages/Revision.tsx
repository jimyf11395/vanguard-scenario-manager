import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { get, post, P, type FilaImportacion, type Importacion } from '../lib/api'
import { fecha, fechaHora, num } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Aviso, Cargando, MensajeError, Titulo } from '../components/ui'

const SEV = {
  ERROR: { t: 'Error', c: 'bg-red-100 text-red-800' },
  ADVERTENCIA: { t: 'Advertencia', c: 'bg-ambar-100 text-ambar-700' },
  OK: { t: 'OK', c: 'bg-hoja-100 text-hoja-700' },
} as const

export default function Revision() {
  const { id = '' } = useParams()
  const nav = useNavigate()
  const qc = useQueryClient()
  const [sev, setSev] = useState<'' | keyof typeof SEV>('')
  const impQ = useQuery({ queryKey: ['importacion', id], queryFn: () => get<Importacion>(`${P}/importaciones/${id}`) })
  const filasQ = useQuery({ queryKey: ['importacion-filas', id, sev], queryFn: () => get<FilaImportacion[]>(`${P}/importaciones/${id}/filas${sev ? `?severidad=${sev}` : ''}`) })
  const confirmarM = useMutation({
    mutationFn: () => post<Importacion>(`${P}/importaciones/${id}/confirmar`),
    onSuccess: (imp) => { qc.invalidateQueries({ queryKey: ['escenarios'] }); nav(`/agricola/escenarios/${imp.escenarioId}`) },
  })
  const descartarM = useMutation({
    mutationFn: () => post<Importacion>(`${P}/importaciones/${id}/descartar`),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['importacion', id] }); qc.invalidateQueries({ queryKey: ['escenarios'] }) },
  })

  if (impQ.isLoading) return <Cargando />
  if (impQ.error) return <MensajeError error={impQ.error} />
  const imp = impQ.data!
  const pendiente = imp.estado === 'VALIDADA'
  const tile = (k: '' | keyof typeof SEV, titulo: string, valor: number, color: string) => (
    <button type="button" onClick={() => setSev(k)} aria-pressed={sev === k}
      className={`rounded-md border px-3 py-2 text-left ${sev === k ? 'border-tinta-900' : 'border-linea'} bg-white`}>
      <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">{titulo}</div>
      <div className={`text-2xl font-semibold tabular-nums ${color}`}>{num(valor)}</div>
    </button>
  )

  return (
    <div>
      <Titulo titulo={`Revisión · ${imp.escenario.nombre}`}
        sub={<>{imp.archivo} · hoja <b>{imp.hoja}</b> · {imp.plantillaNombre} · {imp.escenario.cultivoNombre} {imp.escenario.campaniaCodigo} · subido por {imp.cargadoPor} el {fechaHora(imp.cargadoEn)}</>}
        acciones={pendiente && tieneRol(ROL.planificador) && (
          <>
            <button className="btn-peligro" disabled={descartarM.isPending} onClick={() => descartarM.mutate()}>Descartar</button>
            <button className="btn-primario" disabled={confirmarM.isPending || imp.filasOk + imp.filasAdvertencia === 0} onClick={() => confirmarM.mutate()}>
              {confirmarM.isPending ? 'Guardando…' : `Confirmar ${imp.filasOk + imp.filasAdvertencia} lotes y abrir simulador`}
            </button>
          </>
        )} />
      <div className="space-y-3">
        <MensajeError error={confirmarM.error ?? descartarM.error} />
        {imp.estado === 'CONFIRMADA' && <Aviso tono="hoja">Importación confirmada. <Link className="underline" to={`/agricola/escenarios/${imp.escenarioId}`}>Abrir el simulador</Link>.</Aviso>}
        {imp.estado === 'DESCARTADA' && <Aviso>Importación descartada. El escenario quedó archivado.</Aviso>}
        {pendiente && imp.filasError > 0 && <Aviso>Las {imp.filasError} filas con error no se cargarán. Puedes confirmar el resto o corregir el Excel y volver a subirlo.</Aviso>}
      </div>
      <div className="my-4 grid gap-3 sm:grid-cols-3 lg:grid-cols-6">
        {tile('', 'Filas leídas', imp.filasTotal, '')}
        {tile('OK', 'Sin observaciones', imp.filasOk, 'text-hoja-700')}
        {tile('ADVERTENCIA', 'Con advertencias', imp.filasAdvertencia, 'text-ambar-700')}
        {tile('ERROR', 'Con error', imp.filasError, 'text-red-700')}
        <div className="rounded-md border border-linea bg-white px-3 py-2">
          <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Lotes sin proyección</div>
          <div className="text-2xl font-semibold tabular-nums">{num(imp.lotesSinProyeccion)}</div>
        </div>
        <div className="rounded-md border border-linea bg-white px-3 py-2">
          <div className="text-[11.5px] font-semibold uppercase tracking-wider text-tinta-500">Kg a cargar</div>
          <div className="text-2xl font-semibold tabular-nums">{num(imp.totalKg)}</div>
          <div className="text-xs text-tinta-500">{imp.escenario.etapaBase}</div>
        </div>
      </div>
      <div className="tarjeta overflow-x-auto">
        {filasQ.isLoading ? <Cargando /> : (
          <table className="tabla">
            <thead><tr><th>Fila</th><th>Resultado</th><th>Fundo</th><th>Sector</th><th>Lote</th><th>Variedad</th><th>Poda</th><th>Inicio cosecha</th><th>Fin cosecha</th><th className="text-right">Kg</th><th>Observaciones</th></tr></thead>
            <tbody>
              {filasQ.data?.map((f) => (
                <tr key={f.fila}>
                  <td className="text-tinta-500">{f.fila}</td>
                  <td><span className={`pill ${SEV[f.severidad].c}`}>{SEV[f.severidad].t}</span></td>
                  <td>{f.fundo || '—'}</td><td>{f.sector || '—'}</td><td className="font-medium">{f.lote}</td><td>{f.variedad}</td>
                  {(['PODA', 'INICIO_COSECHA', 'FIN_COSECHA'] as const).map((t) => (
                    <td key={t} className="whitespace-nowrap">{fecha(f.eventos?.[t]?.fecha)}{f.eventos?.[t]?.origen === 'CALCULADO' && <span className="ml-1 text-xs text-tinta-400" title="Calculado por el sistema">calc.</span>}</td>
                  ))}
                  <td className="text-right">{num(f.totalKg ?? 0)}</td>
                  <td className="min-w-[280px] text-xs">{f.mensajes.map((m, i) => <div key={i} className={m.nivel === 'ERROR' ? 'text-red-700' : 'text-ambar-700'}>{m.texto}</div>)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}
