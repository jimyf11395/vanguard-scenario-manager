import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { descargar, get, MO, type CampaniaMO, type ProyeccionMO } from '../lib/api'
import { fecha, fechaHora, num } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Cargando, Estado, MensajeError, Titulo } from '../components/ui'

/** Proyecciones de mano de obra: lista por campaña. */
export default function ManoObra() {
  const nav = useNavigate()
  const [params, setParams] = useSearchParams()
  const campania = params.get('campania') ?? ''
  const camQ = useQuery({ queryKey: ['mo-campanias'], queryFn: () => get<CampaniaMO[]>(`${MO}/campanias`) })
  const proQ = useQuery({
    queryKey: ['mo-proyecciones', campania],
    queryFn: () => get<ProyeccionMO[]>(`${MO}/proyecciones${campania ? `?campania=${campania}` : ''}`),
  })
  const planner = tieneRol(ROL.planificador)
  if (camQ.isLoading) return <Cargando />
  return (
    <div>
      <Titulo titulo="Proyecciones de mano de obra" sub="Jornales por labor, lote y semana. Cada carga crea una versión nueva en borrador."
        acciones={planner && <Link className="btn-primario" to={`/mano-obra/cargar${campania ? `?campania=${campania}` : ''}`}>Cargar proyección</Link>} />
      <MensajeError error={camQ.error ?? proQ.error} />
      <div className="mb-4 flex flex-wrap items-end gap-4">
        <label className="campo">
          <span>Campaña</span>
          <select className="input min-w-[280px]" value={campania} onChange={(e) => setParams(e.target.value ? { campania: e.target.value } : {})}>
            <option value="">Todas las campañas</option>
            {camQ.data?.map((c) => <option key={c.id} value={c.id}>{c.cultivoNombre} · {c.nombre || c.codigo}</option>)}
          </select>
        </label>
      </div>
      {proQ.isLoading && <Cargando />}
      {proQ.data && proQ.data.length === 0 && (
        <div className="tarjeta p-8 text-center text-sm text-tinta-500">
          Aún no hay proyecciones de mano de obra{campania ? ' en esta campaña' : ''}.{' '}
          {planner ? 'Usa "Cargar proyección": descarga la plantilla, complétala y súbela.' : 'Pide a un planner que cargue la primera.'}
        </div>
      )}
      {!!proQ.data?.length && (
        <div className="tarjeta overflow-x-auto">
          <table className="tabla">
            <thead>
              <tr><th>Proyección</th><th>Campaña</th><th>Origen</th><th>Estado</th><th className="text-right">Total</th><th className="text-right">Labores</th><th className="text-right">Lotes</th><th>Semanas</th><th>Cargada</th><th></th></tr>
            </thead>
            <tbody>
              {proQ.data.map((p) => (
                <tr key={p.id} className="hover:bg-fondo">
                  <td>
                    <button className="font-semibold text-marca-700 hover:underline" onClick={() => nav(`/mano-obra/proyecciones/${p.id}`)}>{p.nombre}</button>
                    <div className="text-xs text-tinta-500">{p.tipo === 'PRESUPUESTO' ? 'Presupuesto' : 'Forecast'} · corte {fecha(p.fechaCorte)}</div>
                  </td>
                  <td>{p.cultivoNombre} {p.campaniaCodigo}</td>
                  <td>{p.nombreOrigen || '—'}<div className="max-w-[220px] truncate text-xs text-tinta-500" title={p.archivo}>{p.archivo}</div></td>
                  <td><Estado estado={p.estado} /></td>
                  <td className="whitespace-nowrap text-right">{num(p.total)} <span className="text-xs text-tinta-500">{p.unidad.toLowerCase()}</span></td>
                  <td className="text-right">{p.labores}</td>
                  <td className="text-right">{p.lotes}</td>
                  <td className="whitespace-nowrap text-xs">{p.desde ? `${fecha(p.desde, false)} – ${fecha(p.hasta)}` : '—'}</td>
                  <td className="text-xs text-tinta-500">{p.creadoPor}<br />{fechaHora(p.creadoEn)}</td>
                  <td className="text-right"><button className="btn btn-sm" onClick={() => descargar(`${MO}/proyecciones/${p.id}/exportar`, 'proyeccion_mano_obra.xlsx')}>Excel</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
