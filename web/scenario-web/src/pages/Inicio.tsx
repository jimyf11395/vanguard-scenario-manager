import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { get, MO, P, type Campania, type Escenario } from '../lib/api'
import { num } from '../lib/formato'
import { nombreUsuario } from '../lib/auth'

interface Labor { id: string; area: string }
interface ProyMO { id: string; estado: string }

/** Inicio: un acceso por tipo de proyección. Todas comparten el maestro agrícola (fundos, lotes, campañas). */
export default function Inicio() {
  const camQ = useQuery({ queryKey: ['campanias-proy'], queryFn: () => get<Campania[]>(`${P}/campanias`) })
  const escQ = useQuery({ queryKey: ['escenarios', 'todos'], queryFn: () => get<Escenario[]>(`${P}/escenarios`) })
  const labQ = useQuery({ queryKey: ['mo-labores'], queryFn: () => get<Labor[]>(`${MO}/labores`) })
  const pmoQ = useQuery({ queryKey: ['mo-proyecciones', ''], queryFn: () => get<ProyMO[]>(`${MO}/proyecciones`) })
  const publicados = (escQ.data ?? []).filter((e) => e.estado === 'PUBLICADO').length
  const lotes = (camQ.data ?? []).reduce((a, c) => a + c.lotes, 0)
  const tarjeta = 'tarjeta flex flex-col gap-3 p-6 transition-shadow hover:shadow-[0_6px_24px_-12px_rgba(48,88,106,0.35)]'
  return (
    <div className="space-y-8">
      <div>
        <div className="eyebrow">Hola, {nombreUsuario()}</div>
        <h1 className="mt-1 text-[32px] font-semibold leading-tight text-tinta-900">Proyecciones de Vanguard</h1>
        <p className="mt-1 max-w-3xl text-tinta-500">Cada tipo de proyección es un módulo. Todos usan el mismo maestro agrícola: los fundos, lotes y campañas se configuran una sola vez.</p>
      </div>
      <div className="grid gap-5 md:grid-cols-3">
        <Link to="/agricola/escenarios" className={tarjeta}>
          <span className="eyebrow text-marca-600">Módulo</span>
          <h2 className="text-xl font-semibold text-tinta-900">Proyecciones agrícolas</h2>
          <p className="text-sm text-tinta-500">Fechas de poda y cosecha, y volumen semanal por lote. Carga de Excel, simulador de curvas, análisis de sensibilidad y escenarios versionados.</p>
          <dl className="mt-auto flex gap-6 text-sm">
            <div><dt className="eyebrow">Escenarios</dt><dd className="font-titulo text-xl font-semibold">{num(escQ.data?.length ?? 0)}</dd></div>
            <div><dt className="eyebrow">Publicados</dt><dd className="font-titulo text-xl font-semibold">{num(publicados)}</dd></div>
          </dl>
        </Link>
        <Link to="/mano-obra" className={tarjeta}>
          <span className="eyebrow text-marca-600">Módulo</span>
          <h2 className="text-xl font-semibold text-tinta-900">Mano de obra</h2>
          <p className="text-sm text-tinta-500">Jornales por labor, lote y semana, cargados desde Excel. Labores de campo (poda, raleo, cosecha, limpia) y de packing.</p>
          <dl className="mt-auto flex gap-6 text-sm">
            <div><dt className="eyebrow">Proyecciones</dt><dd className="font-titulo text-xl font-semibold">{num(pmoQ.data?.length ?? 0)}</dd></div>
            <div><dt className="eyebrow">Labores</dt><dd className="font-titulo text-xl font-semibold">{num(labQ.data?.length ?? 0)}</dd></div>
            <div><dt className="eyebrow">Lotes</dt><dd className="font-titulo text-xl font-semibold">{num(lotes)}</dd></div>
          </dl>
        </Link>
        <div className="tarjeta flex flex-col gap-3 border-dashed bg-white/60 p-6">
          <span className="eyebrow">Módulo · próximamente</span>
          <h2 className="text-xl font-semibold text-tinta-500">Ventas</h2>
          <p className="text-sm text-tinta-500">Proyección de ventas por cliente, mercado y semana, conectada al volumen exportable de las proyecciones agrícolas.</p>
        </div>
      </div>
      <div>
        <h2 className="mb-3 text-lg font-semibold text-tinta-900">Maestros</h2>
        <div className="grid gap-5 md:grid-cols-3">
          <Link to="/maestros/agricola" className={tarjeta}>
            <h3 className="font-semibold text-tinta-900">Agrícola</h3>
            <p className="text-sm text-tinta-500">Cultivos, campañas, fundos, sectores, lotes y variedades. Lo usan todos los módulos.</p>
          </Link>
          <Link to="/maestros/mano-obra" className={tarjeta}>
            <h3 className="font-semibold text-tinta-900">Mano de obra</h3>
            <p className="text-sm text-tinta-500">Labores y áreas (Campo, Packing) con su unidad de avance.</p>
          </Link>
          <div className="tarjeta flex flex-col gap-3 border-dashed bg-white/60 p-6">
            <h3 className="font-semibold text-tinta-500">Ventas · próximamente</h3>
            <p className="text-sm text-tinta-500">Clientes, mercados y programas comerciales.</p>
          </div>
        </div>
      </div>
    </div>
  )
}
