import { useEffect, useState, type ReactNode } from 'react'
import { NavLink, Navigate, Route, Routes, useLocation, useParams } from 'react-router-dom'
import { keycloak, nombreUsuario, tieneRol, ROL } from './lib/auth'
import Inicio from './pages/Inicio'
import Escenarios from './pages/Escenarios'
import Cargar from './pages/Cargar'
import Revision from './pages/Revision'
import Simulador from './pages/Simulador'
import Maestro from './pages/Maestro'
import MaestroManoObra from './pages/MaestroManoObra'
import ManoObra from './pages/ManoObra'
import CargarManoObra from './pages/CargarManoObra'
import ProyeccionManoObra from './pages/ProyeccionManoObra'

const ROLES_TXT: Record<string, string> = {
  [ROL.adminMaestro]: 'Admin maestro', [ROL.adminManoObra]: 'Admin mano de obra', [ROL.planificador]: 'Planner', [ROL.aprobador]: 'Aprobador', [ROL.consulta]: 'Consulta',
}

/** Rutas anteriores (/escenarios, /cargar, /maestro…) siguen funcionando: redirigen a su nueva ubicación. */
function Redirigir({ a }: { a: string }) {
  const { id } = useParams()
  const { search } = useLocation()
  return <Navigate to={`${a}${id ? `/${id}` : ''}${search}`} replace />
}

function Grupo({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <div className="space-y-0.5">
      <div className="eyebrow px-3 pb-1 pt-4 text-[10.5px] text-tinta-400">{titulo}</div>
      {children}
    </div>
  )
}

const item = (activo: boolean, nivel = 0) =>
  `flex items-center justify-between rounded-lg py-1.5 text-[14.5px] transition-colors ${nivel ? 'pl-7 pr-3 text-[13.5px]' : 'px-3'} ${
    activo ? 'bg-marca-100 font-bold text-marca-700' : 'text-tinta-700 hover:bg-fondo hover:text-marca-700'}`

function Enlace({ to, children, nivel = 0, fin = false, activo }: { to: string; children: ReactNode; nivel?: number; fin?: boolean; activo?: boolean }) {
  return <NavLink to={to} end={fin} className={({ isActive }) => item(activo ?? isActive, nivel)}>{children}</NavLink>
}

function Proximamente({ children }: { children: ReactNode }) {
  return (
    <span className={`${item(false)} cursor-default text-tinta-400 hover:bg-transparent hover:text-tinta-400`} title="Próximamente">
      {children}<span className="rounded-full bg-fondo px-2 py-0.5 text-[10.5px] font-bold uppercase text-tinta-400">Pronto</span>
    </span>
  )
}

function Menu() {
  const { pathname } = useLocation()
  const enAgricola = pathname.startsWith('/agricola')
  const enManoObra = pathname.startsWith('/mano-obra')
  const planner = tieneRol(ROL.planificador)
  return (
    <nav aria-label="Navegación principal" className="flex-1 overflow-y-auto px-3 pb-4">
      <Enlace to="/" fin>Inicio</Enlace>
      <Grupo titulo="Proyecciones">
        <Enlace to="/agricola/escenarios" activo={enAgricola}>Agrícolas</Enlace>
        {enAgricola && <>
          <Enlace to="/agricola/escenarios" nivel={1} activo={pathname.startsWith('/agricola/escenarios')}>Escenarios</Enlace>
          {planner && <Enlace to="/agricola/cargar" nivel={1}>Cargar proyección</Enlace>}
        </>}
        <Enlace to="/mano-obra" activo={enManoObra}>Mano de obra</Enlace>
        {enManoObra && <>
          <Enlace to="/mano-obra" nivel={1} activo={pathname === '/mano-obra' || pathname.startsWith('/mano-obra/proyecciones')}>Proyecciones</Enlace>
          {planner && <Enlace to="/mano-obra/cargar" nivel={1}>Cargar proyección</Enlace>}
        </>}
        <Proximamente>Ventas</Proximamente>
      </Grupo>
      <Grupo titulo="Maestros">
        <Enlace to="/maestros/agricola">Agrícola</Enlace>
        <Enlace to="/maestros/mano-obra">Mano de obra</Enlace>
        <Proximamente>Ventas</Proximamente>
      </Grupo>
    </nav>
  )
}

export default function App() {
  const roles = Object.keys(ROLES_TXT).filter(tieneRol).map((r) => ROLES_TXT[r])
  const { pathname } = useLocation()
  const [abierto, setAbierto] = useState(false)
  useEffect(() => setAbierto(false), [pathname])
  return (
    <div className="min-h-screen bg-fondo lg:pl-64">
      {/* barra superior solo en pantallas angostas */}
      <header className="sticky top-0 z-30 flex items-center justify-between border-b border-linea bg-white px-4 py-2.5 lg:hidden">
        <NavLink to="/" aria-label="Inicio"><img src="/logo-vanguard.svg" alt="Vanguard Group International" className="h-8 w-auto" /></NavLink>
        <button className="btn btn-sm" aria-expanded={abierto} aria-controls="menu-lateral" onClick={() => setAbierto((x) => !x)}>{abierto ? 'Cerrar' : 'Menú'}</button>
      </header>
      {abierto && <div className="fixed inset-0 z-30 bg-tinta-900/30 lg:hidden" onClick={() => setAbierto(false)} aria-hidden />}
      <aside id="menu-lateral"
        className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col border-r border-linea bg-white transition-transform lg:translate-x-0 ${abierto ? 'translate-x-0' : '-translate-x-full'}`}>
        <NavLink to="/" className="flex items-center gap-3 px-5 pb-3 pt-5" aria-label="Inicio">
          <img src="/logo-vanguard.svg" alt="Vanguard Group International" className="h-9 w-auto" />
          <span className="border-l border-linea pl-3 font-titulo text-[14px] font-semibold leading-tight text-marca-700">Scenario<br />Manager</span>
        </NavLink>
        <Menu />
        <div className="border-t border-linea px-5 py-4 text-sm">
          <div className="font-bold text-tinta-900">{nombreUsuario()}</div>
          <div className="mb-3 text-xs text-tinta-500">{roles.join(' · ') || 'Sin rol asignado'}</div>
          <button className="btn w-full" onClick={() => keycloak.logout({ redirectUri: window.location.origin })}>Salir</button>
        </div>
      </aside>
      <main className="mx-auto max-w-[1440px] px-4 py-6 sm:px-8">
        <Routes>
          <Route path="/" element={<Inicio />} />
          <Route path="/agricola" element={<Navigate to="/agricola/escenarios" replace />} />
          <Route path="/agricola/escenarios" element={<Escenarios />} />
          <Route path="/agricola/escenarios/:id" element={<Simulador />} />
          <Route path="/agricola/cargar" element={<Cargar />} />
          <Route path="/agricola/importaciones/:id" element={<Revision />} />
          <Route path="/mano-obra" element={<ManoObra />} />
          <Route path="/mano-obra/cargar" element={<CargarManoObra />} />
          <Route path="/mano-obra/proyecciones/:id" element={<ProyeccionManoObra />} />
          <Route path="/maestros" element={<Navigate to="/maestros/agricola" replace />} />
          <Route path="/maestros/agricola" element={<Maestro />} />
          <Route path="/maestros/mano-obra" element={<MaestroManoObra />} />
          <Route path="/maestro" element={<Redirigir a="/maestros/agricola" />} />
          <Route path="/escenarios" element={<Redirigir a="/agricola/escenarios" />} />
          <Route path="/escenarios/:id" element={<Redirigir a="/agricola/escenarios" />} />
          <Route path="/cargar" element={<Redirigir a="/agricola/cargar" />} />
          <Route path="/importaciones/:id" element={<Redirigir a="/agricola/importaciones" />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  )
}
