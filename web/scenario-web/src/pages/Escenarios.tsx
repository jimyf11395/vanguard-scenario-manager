import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { descargar, get, P, type Campania, type Escenario } from '../lib/api'
import { fecha, fechaHora, num } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Aviso, Cargando, Estado, MensajeError, Titulo } from '../components/ui'

export default function Escenarios() {
  const nav = useNavigate()
  const [params, setParams] = useSearchParams()
  const [archivados, setArchivados] = useState(false)
  const camQ = useQuery({ queryKey: ['campanias-proy'], queryFn: () => get<Campania[]>(`${P}/campanias`) })
  const campania = params.get('campania') ?? ''
  useEffect(() => {
    if (!campania && camQ.data?.length) setParams({ campania: camQ.data[0].id }, { replace: true })
  }, [campania, camQ.data, setParams])
  const cam = camQ.data?.find((c) => c.id === campania)
  const escQ = useQuery({
    queryKey: ['escenarios', campania, archivados],
    queryFn: () => get<Escenario[]>(`${P}/escenarios?campania=${campania}&archivados=${archivados}`),
    enabled: !!campania,
  })

  if (camQ.isLoading) return <Cargando />
  return (
    <div>
      <Titulo titulo="Escenarios" sub="Presupuestos y forecasts por campaña. Abre uno para ver su curva, compararlo y ajustarlo."
        acciones={tieneRol(ROL.planificador) && <Link className="btn-primario" to={`/agricola/cargar${campania ? `?campania=${campania}` : ''}`}>Cargar proyección</Link>} />
      <MensajeError error={camQ.error} />
      {camQ.data?.length === 0 && (
        <Aviso>Todavía no hay campañas disponibles. Configura el maestro (Maestro → Carga masiva) y espera unos segundos a que llegue por Kafka.</Aviso>
      )}
      {!!camQ.data?.length && (
        <div className="mb-4 flex flex-wrap items-end gap-4">
          <label className="campo">
            <span>Campaña</span>
            <select className="input min-w-[280px]" value={campania} onChange={(e) => setParams({ campania: e.target.value })}>
              {camQ.data.map((c) => <option key={c.id} value={c.id}>{c.cultivoNombre} · {c.nombre || c.codigo} ({c.lotes} lotes)</option>)}
            </select>
          </label>
          <label className="flex items-center gap-2 pb-1.5 text-sm">
            <input type="checkbox" checked={archivados} onChange={(e) => setArchivados(e.target.checked)} /> Incluir archivados
          </label>
          {cam && <span className="pb-1.5 text-sm text-tinta-500">{fecha(cam.fechaInicio)} a {fecha(cam.fechaFin)} · unidad comercial: {cam.unidadComercial}</span>}
        </div>
      )}
      <MensajeError error={escQ.error} />
      {escQ.isLoading && <Cargando />}
      {escQ.data && escQ.data.length === 0 && (
        <div className="tarjeta p-8 text-center text-sm text-tinta-500">
          Esta campaña aún no tiene escenarios. {tieneRol(ROL.planificador) ? 'Usa "Cargar proyección" para subir el primer Excel.' : 'Pide a un planner que cargue la primera proyección.'}
        </div>
      )}
      {!!escQ.data?.length && (
        <div className="tarjeta overflow-x-auto">
          <table className="tabla">
            <thead>
              <tr><th>Escenario</th><th>Origen</th><th>Estado</th><th className="text-right">Kg exportable</th>{cam && cam.kgUnidadComercial !== 1 && <th className="text-right">{cam.unidadComercial}</th>}<th className="text-right">Lotes</th><th className="text-right">Ajustes</th><th>Última modificación</th><th></th></tr>
            </thead>
            <tbody>
              {escQ.data.map((e) => (
                <tr key={e.id} className="hover:bg-fondo">
                  <td>
                    <button className="font-semibold text-marca-700 hover:underline" onClick={() => nav(e.estado === 'BORRADOR' && e.importacionId ? `/agricola/importaciones/${e.importacionId}` : `/agricola/escenarios/${e.id}`)}>{e.nombre}</button>
                    <div className="text-xs text-tinta-500">{e.tipo === 'PRESUPUESTO' ? 'Presupuesto' : 'Forecast'} · corte {fecha(e.fechaCorte)}</div>
                  </td>
                  <td>{e.nombreOrigen || '—'}</td>
                  <td><Estado estado={e.estado} /></td>
                  <td className="text-right">{e.totalKgExportable == null ? '—' : num(e.totalKgExportable)}</td>
                  {cam && cam.kgUnidadComercial !== 1 && <td className="text-right">{e.totalKgExportable == null ? '—' : num(e.totalKgExportable / cam.kgUnidadComercial)}</td>}
                  <td className="text-right">{e.lotes}</td>
                  <td className="text-right">{e.ajustes}</td>
                  <td className="text-xs text-tinta-500">{e.modificadoPor}<br />{fechaHora(e.modificadoEn)}</td>
                  <td className="whitespace-nowrap text-right">
                    {e.estado !== 'BORRADOR' && <button className="btn" onClick={() => descargar(`${P}/escenarios/${e.id}/exportar`, 'escenario.xlsx')}>Excel</button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
