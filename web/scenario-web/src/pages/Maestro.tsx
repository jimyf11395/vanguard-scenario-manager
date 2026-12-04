import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { del, descargar, get, post, put, M } from '../lib/api'
import { fechaHora, num } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Aviso, Cargando, MensajeError, Segmentos, Titulo } from '../components/ui'
import TablaMaestro, { type Columna, type Opcion } from '../components/TablaMaestro'
import Poligono from '../components/Poligono'

interface CampaniaM { id: string; codigo: string; nombre: string; cultivoCodigo: string; cultivoNombre: string; fechaInicio: string; fechaFin: string; estado: string; lotes: number; haTotales: number; haProductivas: number }
interface LoteM { id: string; loteId: string; lote: string; codigosAnteriores: string[]; centroCosto: string; fundoId: string; fundo: string; sectorId: string; sectorCodigo: string; sector: string; sistemaId: string; sistema: string; variedadId: string; variedad: string; variedadColor: string; portainjertoId: string; portainjerto: string; haTotales: number; haProductivas: number; fechaPlantacion: string; activo: boolean; areaPoligonoHa: number; poligonoArchivo: string; plantasTotales: number; anioProductivo: number; estadoProductivo: string; modificadoPor: string; modificadoEn: string }
interface Variedad { id: string; cultivoCodigo: string; cultivoNombre: string; codigo: string; nombre: string; color: string; casaGeneticaId: string; casaGenetica: string; lotes: number; alias: { id: string; valor: string }[] }
interface Alias { id: string; valor: string; variedadId: string; variedad: string; cultivoCodigo: string }
interface Catalogo { id: string; cultivoCodigo: string; codigo: string; nombre: string; lotes: number }
interface Casa { id: string; codigo: string; nombre: string; variedades: number }
interface Sector { id: string; codigo: string; nombre: string; fundoId: string; fundo: string; cultivoCodigo: string; lotes: number; haTotales: number; haProductivas: number }
interface Fundo { id: string; codigo: string; nombre: string; cultivoCodigo: string; cultivoNombre: string; lotes: number; haTotales: number; haProductivas: number; campaniaReferencia: string | null; areaPoligonoHa: number; poligonoArchivo: string; sectores: { id: string; codigo: string; nombre: string }[] }
interface Cultivo { id: string; codigo: string; nombre: string; unidadComercial: string; kgUnidadComercial: number; etiquetaSector: string; fundos: number; campanias: number }
interface RegistroBitacora { id: string; fecha: string; usuario: string; ip: string; origen: string; operacion: 'CREAR' | 'MODIFICAR' | 'ELIMINAR'; entidad: string; registro: string; descripcion: string; antes: Record<string, string>; despues: Record<string, string>; campos: string[] }

type Pestania = 'lotes' | 'fundos' | 'variedades' | 'catalogos' | 'campanias' | 'carga' | 'historial'

const ENTIDADES: Record<string, string> = {
  LOTE_CAMPANIA: 'Lote en campaña', LOTE: 'Lote', FUNDO: 'Fundo', SECTOR: 'Sector', VARIEDAD: 'Variedad', ALIAS: 'Alias',
  PORTAINJERTO: 'Portainjerto', SISTEMA: 'Sistema', CAMPANIA: 'Campaña', CULTIVO: 'Cultivo', CASA_GENETICA: 'Casa genética', UNIDAD_NEGOCIO: 'Unidad de negocio (histórico)',
}
const CAMPOS: Record<string, string> = {
  codigo: 'Código', nombre: 'Nombre', sector: 'Sector', fundo: 'Fundo', areaHa: 'Ha totales', fechaPlantacion: 'Plantación', activo: 'Activo',
  variedad: 'Variedad', portainjerto: 'Portainjerto', sistema: 'Sistema', areaProductivaHa: 'Ha productivas', plantasTotales: 'Plantas',
  anioProductivo: 'Año productivo', estadoProductivo: 'Estado productivo', fechaInicio: 'Inicio', fechaFin: 'Fin', estado: 'Estado',
  unidadComercial: 'Unidad comercial', kgUnidadComercial: 'Kg por unidad', etiquetaSector: 'Etiqueta del sector', alias: 'Alias',
  campania: 'Campaña', lote: 'Lote', cultivo: 'Cultivo', unidadNegocio: 'Unidad de negocio', centroCosto: 'Centro de costo',
  areaPoligonoHa: 'Área del polígono (ha)', poligonoArchivo: 'Archivo del polígono', codigosAnteriores: 'Códigos anteriores', color: 'Color', casaGenetica: 'Casa genética',
}
const OPERACION = { CREAR: { t: 'Creado', c: 'bg-hoja-100 text-hoja-700' }, MODIFICAR: { t: 'Modificado', c: 'bg-marca-100 text-marca-700' }, ELIMINAR: { t: 'Eliminado', c: 'bg-red-100 text-red-800' } }
const limpiar = (v: string | undefined) => (v == null || v === '' ? '—' : /^-?\d+\.\d+$/.test(v) ? String(+v) : v)
const ha = (v: number | null | undefined) => (v == null ? '—' : num(v, 2))
/** Color de la variedad: lista cerrada (Roja, Verde, Negra o "-"). */
const COLORES: Opcion[] = [{ v: '', t: '-' }, { v: 'ROJA', t: 'Roja' }, { v: 'VERDE', t: 'Verde' }, { v: 'NEGRA', t: 'Negra' }]
const MUESTRA: Record<string, string> = { ROJA: '#b23a48', VERDE: '#8db33a', NEGRA: '#2e2a33' }
function ColorVariedad({ color }: { color: string }) {
  if (!color) return <span className="text-tinta-400">-</span>
  return <span className="inline-flex items-center gap-1.5"><span className="h-3 w-3 rounded-full border border-linea" style={{ background: MUESTRA[color] }} />{COLORES.find((c) => c.v === color)?.t}</span>
}

export default function Maestro() {
  const [tab, setTab] = useState<Pestania>('lotes')
  const admin = tieneRol(ROL.adminMaestro)
  return (
    <div>
      <Titulo titulo="Maestro agrícola" sub="Referencia contra la que se valida cada proyección. Todo cambio queda registrado en el historial con el valor anterior y el nuevo." />
      {!admin && <div className="mb-4"><Aviso tono="uva">Vista de consulta. Solo el rol Admin maestro puede modificar.</Aviso></div>}
      <div className="mb-5 overflow-x-auto">
        <Segmentos etiqueta="Sección" valor={tab} onChange={setTab} opciones={[
          { v: 'lotes', t: 'Lotes por campaña' }, { v: 'fundos', t: 'Fundos y sectores' }, { v: 'variedades', t: 'Variedades y alias' },
          { v: 'catalogos', t: 'Catálogos' }, { v: 'campanias', t: 'Campañas' }, { v: 'carga', t: 'Carga masiva' }, { v: 'historial', t: 'Historial de cambios' },
        ]} />
      </div>
      {tab === 'lotes' && <Lotes admin={admin} />}
      {tab === 'fundos' && <Fundos admin={admin} />}
      {tab === 'variedades' && <Variedades admin={admin} />}
      {tab === 'catalogos' && <Catalogos admin={admin} />}
      {tab === 'campanias' && <Campanias admin={admin} />}
      {tab === 'carga' && <Carga admin={admin} />}
      {tab === 'historial' && <Historial />}
    </div>
  )
}

// ------------------------------------------------------------------ datos compartidos

function useInvalidar() {
  const qc = useQueryClient()
  return () => {
    qc.invalidateQueries({ predicate: (q) => String(q.queryKey[0]).startsWith('m-') })
    qc.invalidateQueries({ queryKey: ['campanias-proy'] })
  }
}
const useCampanias = () => useQuery({ queryKey: ['m-campanias'], queryFn: () => get<CampaniaM[]>(`${M}/campanias`) })
const useFundos = () => useQuery({ queryKey: ['m-fundos'], queryFn: () => get<Fundo[]>(`${M}/fundos`) })
const useCultivos = () => useQuery({ queryKey: ['m-cultivos'], queryFn: () => get<Cultivo[]>(`${M}/cultivos`) })
const useCasas = () => useQuery({ queryKey: ['m-casas'], queryFn: () => get<Casa[]>(`${M}/casas-geneticas`) })
const useVariedades = (cultivo?: string) => useQuery({ queryKey: ['m-variedades', cultivo ?? '*'], queryFn: () => get<Variedad[]>(`${M}/variedades${cultivo ? `?cultivo=${cultivo}` : ''}`) })
const useCatalogo = (ruta: 'portainjertos' | 'sistemas', cultivo?: string) =>
  useQuery({ queryKey: [`m-${ruta}`, cultivo ?? '*'], queryFn: () => get<Catalogo[]>(`${M}/${ruta}${cultivo ? `?cultivo=${cultivo}` : ''}`) })
/** Opciones de cultivo leídas del maestro (nunca escritas a mano): si cambias el nombre, cambia en todos los dropdowns. */
function useOpcionesCultivo(): Opcion[] {
  const q = useCultivos()
  return (q.data ?? []).map((c) => ({ v: c.codigo, t: c.nombre }))
}

function Seccion({ titulo, sub, children }: { titulo: string; sub?: ReactNode; children: ReactNode }) {
  return (
    <section className="space-y-2">
      <div><h2 className="text-lg font-semibold text-tinta-900">{titulo}</h2>{sub && <p className="text-sm text-tinta-500">{sub}</p>}</div>
      {children}
    </section>
  )
}

function Panel({ titulo, onCerrar, children }: { titulo: string; onCerrar: () => void; children: ReactNode }) {
  return (
    <div className="tarjeta mb-4 border-marca-200">
      <div className="flex items-center justify-between border-b border-linea px-4 py-2">
        <h2 className="text-sm font-semibold">{titulo}</h2>
        <button className="btn btn-sm" onClick={onCerrar}>Cerrar</button>
      </div>
      <div className="max-h-[420px] overflow-auto">{children}</div>
    </div>
  )
}

function HistorialRegistro({ titulo, registros, onCerrar }: { titulo: string; registros: string[]; onCerrar: () => void }) {
  const q = useQuery({
    queryKey: ['m-bitacora', ...registros],
    queryFn: () => get<{ total: number; filas: RegistroBitacora[] }>(`${M}/bitacora?${registros.map((r) => `registro=${r}`).join('&')}&limite=200`),
  })
  return (
    <Panel titulo={titulo} onCerrar={onCerrar}>
      {q.isLoading ? <Cargando /> : q.error ? <div className="p-3"><MensajeError error={q.error} /></div> : <TablaBitacora filas={q.data!.filas} />}
    </Panel>
  )
}

function useHistorial() {
  const [h, setH] = useState<{ titulo: string; registros: string[] } | null>(null)
  const panel = h && <HistorialRegistro titulo={h.titulo} registros={h.registros} onCerrar={() => setH(null)} />
  return { abrir: (titulo: string, ...registros: string[]) => setH({ titulo, registros }), panel }
}

function usePoligono(admin: boolean) {
  const [p, setP] = useState<{ tipo: 'lotes' | 'fundos'; id: string; titulo: string; area?: number } | null>(null)
  const panel = p && <Poligono key={p.tipo + p.id} tipo={p.tipo} id={p.id} titulo={p.titulo} areaDeclaradaHa={p.area} editable={admin} onCerrar={() => setP(null)} />
  return { abrir: (tipo: 'lotes' | 'fundos', id: string, titulo: string, area?: number) => setP({ tipo, id, titulo, area }), panel }
}

const celdaPoligono = (area: number, archivo: string) => (area > 0 ? <span title={archivo}>{num(area, 2)} ha</span> : <span className="text-tinta-400">—</span>)

// ------------------------------------------------------------------ lotes por campaña

function Lotes({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const camQ = useCampanias()
  const [cam, setCam] = useState('')
  const [buscar, setBuscar] = useState('')
  const hist = useHistorial()
  const pol = usePoligono(admin)
  useEffect(() => { if (!cam && camQ.data?.length) setCam(camQ.data[0].id) }, [camQ.data, cam])
  const c = camQ.data?.find((x) => x.id === cam)
  const cultivo = c?.cultivoCodigo
  const lotesQ = useQuery({ queryKey: ['m-lotes', cam], queryFn: () => get<LoteM[]>(`${M}/campanias/${cam}/lotes`), enabled: !!cam })
  const varQ = useVariedades(cultivo)
  const porQ = useCatalogo('portainjertos', cultivo)
  const sisQ = useCatalogo('sistemas', cultivo)
  const funQ = useFundos()
  const culQ = useCultivos()
  const etiquetaSector = culQ.data?.find((x) => x.codigo === cultivo)?.etiquetaSector ?? 'Sector'
  const fundos = (funQ.data ?? []).filter((f) => f.cultivoCodigo === cultivo)
  const sectoresDe = (fundoId: string) => fundos.find((f) => f.id === fundoId)?.sectores ?? []
  const general = (fundoId: string) => sectoresDe(fundoId).find((s) => s.codigo === 'GENERAL')?.id ?? sectoresDe(fundoId)[0]?.id ?? ''

  const columnas: Columna<LoteM>[] = [
    { campo: 'fundoId', titulo: 'Fundo', tipo: 'seleccion', ancho: 'w-40', opciones: () => fundos.map((f) => ({ v: f.id, t: f.nombre })), alCambiar: (_f, v) => ({ sectorId: general(v) }) },
    { campo: 'sectorId', titulo: etiquetaSector, tipo: 'seleccion', ancho: 'w-28', opciones: (f) => sectoresDe(f.fundoId).map((s) => ({ v: s.id, t: s.codigo })) },
    { campo: 'lote', titulo: 'Lote', ancho: 'w-24', mostrar: (f) => <span title={f.codigosAnteriores?.length ? `Antes: ${f.codigosAnteriores.join(', ')}` : undefined}><b>{f.lote}</b>{f.codigosAnteriores?.length ? <span className="ml-1 text-xs text-tinta-400">({f.codigosAnteriores.join(', ')})</span> : null}</span> },
    { campo: 'centroCosto', titulo: 'Centro de costo', ancho: 'w-28' },
    { campo: 'haTotales', titulo: 'Ha totales', tipo: 'numero', derecha: true, ancho: 'w-24', paso: '0.01' },
    { campo: 'haProductivas', titulo: 'Ha productivas', tipo: 'numero', derecha: true, ancho: 'w-24', paso: '0.01' },
    { campo: 'sistemaId', titulo: 'Sistema', tipo: 'seleccion', ancho: 'w-32', opciones: () => (sisQ.data ?? []).map((v) => ({ v: v.id, t: v.nombre })) },
    { campo: 'variedadId', titulo: 'Variedad', tipo: 'seleccion', ancho: 'w-44', opciones: () => (varQ.data ?? []).map((v) => ({ v: v.id, t: v.nombre })),
      mostrar: (f) => <span className="inline-flex items-center gap-1.5">{f.variedadColor && <span className="h-3 w-3 rounded-full border border-linea" style={{ background: MUESTRA[f.variedadColor] }} title={f.variedadColor} />}{f.variedad}</span> },
    { campo: 'portainjertoId', titulo: 'Portainjerto', tipo: 'seleccion', ancho: 'w-36', opciones: () => (porQ.data ?? []).map((v) => ({ v: v.id, t: v.nombre })) },
    { campo: 'fechaPlantacion', titulo: 'Plantación', tipo: 'fecha', ancho: 'w-36' },
    { campo: 'activo', titulo: 'Activo', tipo: 'si_no' },
    { campo: 'plantasTotales', titulo: 'Plantas', tipo: 'numero', derecha: true, ancho: 'w-24', paso: '1' },
    { campo: 'anioProductivo', titulo: 'Año', tipo: 'numero', derecha: true, ancho: 'w-16', paso: '1' },
    { campo: 'estadoProductivo', titulo: 'Estado', ancho: 'w-28' },
    { campo: 'areaPoligonoHa', titulo: 'Polígono', soloLectura: true, derecha: true, mostrar: (f) => celdaPoligono(f.areaPoligonoHa, f.poligonoArchivo) },
    { campo: 'modificadoEn', titulo: 'Modificado', soloLectura: true, mostrar: (f) => <span className="text-xs text-tinta-500">{f.modificadoPor ?? '—'} · {f.modificadoEn ? fechaHora(f.modificadoEn) : ''}</span> },
  ]
  const cuerpo = (l: LoteM) => ({
    fundoId: l.fundoId, sectorId: l.sectorId, lote: l.lote, centroCosto: l.centroCosto ?? '', haTotales: l.haTotales,
    haProductivas: l.haProductivas ?? l.haTotales, sistemaId: l.sistemaId, fechaPlantacion: l.fechaPlantacion || '1900-01-01', activo: l.activo,
    variedadId: l.variedadId, portainjertoId: l.portainjertoId, plantasTotales: l.plantasTotales ?? 0, anioProductivo: l.anioProductivo ?? 0,
    estadoProductivo: l.estadoProductivo ?? '',
  })
  const filas = (lotesQ.data ?? []).filter((l) => !buscar || `${l.fundo} ${l.lote} ${l.variedad} ${l.sectorCodigo} ${l.centroCosto} ${(l.codigosAnteriores ?? []).join(' ')}`.toLowerCase().includes(buscar.toLowerCase()))
  const tot = filas.reduce((a, l) => ({ t: a.t + Number(l.haTotales), p: a.p + Number(l.haProductivas) }), { t: 0, p: 0 })
  if (camQ.isLoading) return <Cargando />
  if (!camQ.data?.length) return <Aviso>No hay campañas. Empieza por la pestaña Carga masiva.</Aviso>
  const cerrada = c?.estado === 'CERRADA'
  const noAplica = (q: typeof porQ) => q.data?.find((x) => x.codigo === 'NO_APLICA')?.id ?? q.data?.[0]?.id ?? ''
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-4">
        <label className="campo"><span>Campaña</span>
          <select className="input min-w-[260px]" value={cam} onChange={(e) => setCam(e.target.value)}>
            {camQ.data.map((x) => <option key={x.id} value={x.id}>{x.cultivoNombre} · {x.nombre || x.codigo}{x.estado === 'CERRADA' ? ' (cerrada)' : ''}</option>)}
          </select>
        </label>
        <label className="campo"><span>Buscar</span><input className="input" value={buscar} onChange={(e) => setBuscar(e.target.value)} placeholder="Lote, fundo, variedad o centro de costo" /></label>
        <span className="pb-1.5 text-sm text-tinta-500">{filas.length} lotes · <b>{num(tot.t, 1)}</b> ha totales · <b>{num(tot.p, 1)}</b> ha productivas</span>
      </div>
      {cerrada && <Aviso>La campaña está cerrada: sus lotes no se pueden modificar. Reábrela en la pestaña Campañas.</Aviso>}
      {hist.panel}
      {pol.panel}
      {lotesQ.isLoading ? <Cargando /> : (
        <TablaMaestro<LoteM> filas={filas} columnas={columnas} clave={(l) => l.id} editable={admin && !cerrada}
          onGuardar={(l) => put(`${M}/campanias/${cam}/lotes/${l.id}`, cuerpo(l)).then(inv)}
          onCrear={(l) => post(`${M}/campanias/${cam}/lotes`, cuerpo(l)).then(inv)}
          nuevo={() => {
            const f = fundos[0]?.id ?? ''
            return { id: '', loteId: '', lote: '', codigosAnteriores: [], centroCosto: '', fundoId: f, fundo: '', sectorId: general(f), sectorCodigo: '', sector: '',
              sistemaId: noAplica(sisQ), sistema: '', variedadId: varQ.data?.[0]?.id ?? '', variedad: '', variedadColor: '', portainjertoId: noAplica(porQ), portainjerto: '',
              haTotales: 0, haProductivas: 0, fechaPlantacion: '', activo: true, areaPoligonoHa: 0, poligonoArchivo: '', plantasTotales: 0, anioProductivo: 0,
              estadoProductivo: '', modificadoPor: '', modificadoEn: '' }
          }}
          textoNuevo="Agregar lote"
          onEliminar={(l) => del(`${M}/campanias/${cam}/lotes/${l.id}`).then(inv)}
          onHistorial={(l) => hist.abrir(`Historial del lote ${l.lote} · ${l.fundo}`, l.loteId, l.id)}
          accionesExtra={(l) => <button className="btn btn-sm" onClick={() => pol.abrir('lotes', l.loteId, `Polígono del lote ${l.lote} · ${l.fundo}`, Number(l.haTotales))}>Polígono</button>}
          vacio="No hay lotes que coincidan." />
      )}
      <p className="text-xs text-tinta-500">Ha totales y sistema son del lote; ha productivas, variedad, portainjerto, plantas y edad son del lote en esta campaña. Las ha productivas no pueden superar las totales. Si cambias el código de un lote, el anterior queda registrado (entre paréntesis) y la importación de Excel lo sigue reconociendo.</p>
    </div>
  )
}

// ------------------------------------------------------------------ fundos y sectores

function Fundos({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const fQ = useFundos()
  const cultivos = useOpcionesCultivo()
  const sQ = useQuery({ queryKey: ['m-sectores'], queryFn: () => get<Sector[]>(`${M}/sectores`) })
  const hist = useHistorial()
  const pol = usePoligono(admin)
  const fundos = (fQ.data ?? []).map((f) => ({ v: f.id, t: `${f.nombre} · ${f.cultivoNombre}` }))
  const totales = (fQ.data ?? []).reduce((a, f) => ({ t: a.t + Number(f.haTotales), p: a.p + Number(f.haProductivas) }), { t: 0, p: 0 })
  if (fQ.isLoading) return <Cargando />
  return (
    <div className="space-y-6">
      {hist.panel}
      {pol.panel}
      <Seccion titulo="Fundos" sub={<>Ha productivas de la campaña más reciente de cada cultivo. Total: <b>{num(totales.t, 1)}</b> ha totales · <b>{num(totales.p, 1)}</b> ha productivas.</>}>
        <TablaMaestro<Fundo> filas={fQ.data ?? []} clave={(f) => f.id} editable={admin}
          columnas={[
            { campo: 'cultivoCodigo', titulo: 'Cultivo', tipo: 'seleccion', ancho: 'w-36', opciones: () => cultivos },
            { campo: 'codigo', titulo: 'Código', ancho: 'w-20', mostrar: (f) => <span className="font-mono text-xs font-bold">{f.codigo}</span> },
            { campo: 'nombre', titulo: 'Nombre', ancho: 'w-52', mostrar: (f) => <b>{f.nombre}</b> },
            { campo: 'lotes', titulo: 'Lotes', soloLectura: true, derecha: true },
            { campo: 'haTotales', titulo: 'Ha totales', soloLectura: true, derecha: true, mostrar: (f) => ha(f.haTotales) },
            { campo: 'haProductivas', titulo: 'Ha productivas', soloLectura: true, derecha: true, mostrar: (f) => <span title={f.campaniaReferencia ? `Campaña ${f.campaniaReferencia}` : ''}>{ha(f.haProductivas)}</span> },
            { campo: 'areaPoligonoHa', titulo: 'Polígono', soloLectura: true, derecha: true, mostrar: (f) => celdaPoligono(f.areaPoligonoHa, f.poligonoArchivo) },
          ]}
          onGuardar={(f) => put(`${M}/fundos/${f.id}`, { cultivo: f.cultivoCodigo, codigo: f.codigo, nombre: f.nombre }).then(inv)}
          onCrear={(f) => post(`${M}/fundos`, { cultivo: f.cultivoCodigo, codigo: f.codigo, nombre: f.nombre }).then(inv)}
          nuevo={() => ({ id: '', codigo: '', nombre: '', cultivoCodigo: cultivos[0]?.v ?? '', cultivoNombre: '', lotes: 0, haTotales: 0, haProductivas: 0, campaniaReferencia: null, areaPoligonoHa: 0, poligonoArchivo: '', sectores: [] })}
          textoNuevo="Agregar fundo"
          onEliminar={(f) => del(`${M}/fundos/${f.id}`).then(inv)}
          bloqueoEliminar={(f) => (f.lotes > 0 ? `Tiene ${f.lotes} lotes` : null)}
          onHistorial={(f) => hist.abrir(`Historial del fundo ${f.nombre}`, f.id)}
          accionesExtra={(f) => <button className="btn btn-sm" onClick={() => pol.abrir('fundos', f.id, `Polígono del fundo ${f.nombre}`, Number(f.haTotales))}>Polígono</button>} />
        <p className="text-xs text-tinta-500">El código del fundo tiene 2 caracteres (CH, ML, PI…). El cultivo solo se cambia si el fundo no tiene lotes.</p>
      </Seccion>
      <Seccion titulo="Sectores" sub="En arándano el sector es el Equipo. Mover un sector a otro fundo (mismo cultivo) mueve también sus lotes.">
        <TablaMaestro<Sector> filas={sQ.data ?? []} clave={(s) => s.id} editable={admin}
          columnas={[
            { campo: 'fundoId', titulo: 'Fundo', tipo: 'seleccion', ancho: 'w-56', opciones: () => fundos },
            { campo: 'codigo', titulo: 'Código', ancho: 'w-32', mostrar: (s) => <span className="font-mono text-xs">{s.codigo}</span> },
            { campo: 'nombre', titulo: 'Nombre', ancho: 'w-48' },
            { campo: 'lotes', titulo: 'Lotes', soloLectura: true, derecha: true },
            { campo: 'haTotales', titulo: 'Ha totales', soloLectura: true, derecha: true, mostrar: (s) => ha(s.haTotales) },
            { campo: 'haProductivas', titulo: 'Ha productivas', soloLectura: true, derecha: true, mostrar: (s) => ha(s.haProductivas) },
          ]}
          onGuardar={(s) => put(`${M}/sectores/${s.id}`, { fundoId: s.fundoId, codigo: s.codigo, nombre: s.nombre }).then(inv)}
          onCrear={(s) => post(`${M}/sectores`, { fundoId: s.fundoId, codigo: s.codigo, nombre: s.nombre }).then(inv)}
          nuevo={() => ({ id: '', codigo: '', nombre: '', fundoId: fundos[0]?.v ?? '', fundo: '', cultivoCodigo: '', lotes: 0, haTotales: 0, haProductivas: 0 })}
          textoNuevo="Agregar sector"
          onEliminar={(s) => del(`${M}/sectores/${s.id}`).then(inv)}
          bloqueoEliminar={(s) => (s.codigo === 'GENERAL' ? 'Sector por defecto del fundo' : s.lotes > 0 ? `Tiene ${s.lotes} lotes` : null)}
          onHistorial={(s) => hist.abrir(`Historial del sector ${s.codigo} · ${s.fundo}`, s.id)} />
      </Seccion>
    </div>
  )
}

// ------------------------------------------------------------------ variedades y alias

function Variedades({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const cultivos = useOpcionesCultivo()
  const [cultivo, setCultivo] = useState('')
  useEffect(() => { if (!cultivo && cultivos.length) setCultivo(cultivos[0].v) }, [cultivos, cultivo])
  const varQ = useVariedades(cultivo || undefined)
  const todasQ = useVariedades()
  const casasQ = useCasas()
  const aliQ = useQuery({ queryKey: ['m-alias', cultivo], queryFn: () => get<Alias[]>(`${M}/alias?cultivo=${cultivo}`), enabled: !!cultivo })
  const hist = useHistorial()
  const casas = (casasQ.data ?? []).map((c) => ({ v: c.id, t: c.nombre }))
  const opcionesVar = (cul: string) => (todasQ.data ?? []).filter((v) => v.cultivoCodigo === cul).map((v) => ({ v: v.id, t: v.nombre }))
  if (!cultivo) return <Cargando />
  return (
    <div className="space-y-6">
      <Segmentos etiqueta="Cultivo" valor={cultivo} onChange={setCultivo} opciones={cultivos} />
      {hist.panel}
      <Seccion titulo="Variedades" sub="Código de 3 caracteres. El color (Roja, Verde, Negra o -) se muestra también en la lista de lotes.">
        <TablaMaestro<Variedad> filas={varQ.data ?? []} clave={(v) => v.id} editable={admin}
          columnas={[
            { campo: 'cultivoCodigo', titulo: 'Cultivo', tipo: 'seleccion', ancho: 'w-32', opciones: () => cultivos },
            { campo: 'codigo', titulo: 'Código', ancho: 'w-20', mostrar: (v) => <span className="font-mono text-xs font-bold">{v.codigo}</span> },
            { campo: 'nombre', titulo: 'Nombre', ancho: 'w-52', mostrar: (v) => <b>{v.nombre}</b> },
            { campo: 'color', titulo: 'Color', tipo: 'seleccion', ancho: 'w-28', opciones: () => COLORES, mostrar: (v) => <ColorVariedad color={v.color} /> },
            { campo: 'casaGeneticaId', titulo: 'Casa genética', tipo: 'seleccion', ancho: 'w-44', opciones: () => casas },
            { campo: 'alias', titulo: 'Alias', soloLectura: true, mostrar: (v) => <span className="text-xs text-tinta-500">{v.alias.map((a) => a.valor).join(' · ') || '—'}</span> },
            { campo: 'lotes', titulo: 'Lotes', soloLectura: true, derecha: true },
          ]}
          onGuardar={(v) => put(`${M}/variedades/${v.id}`, { cultivo: v.cultivoCodigo, codigo: v.codigo, nombre: v.nombre, color: v.color ?? '', casaGeneticaId: v.casaGeneticaId }).then(inv)}
          onCrear={(v) => post(`${M}/variedades`, { cultivo: v.cultivoCodigo, codigo: v.codigo, nombre: v.nombre, color: v.color ?? '', casaGeneticaId: v.casaGeneticaId }).then(inv)}
          nuevo={() => ({ id: '', cultivoCodigo: cultivo, cultivoNombre: '', codigo: '', nombre: '', color: '', casaGeneticaId: casas[0]?.v ?? '', casaGenetica: '', lotes: 0, alias: [] })}
          textoNuevo="Agregar variedad"
          onEliminar={(v) => del(`${M}/variedades/${v.id}`).then(inv)}
          bloqueoEliminar={(v) => (v.lotes > 0 ? `Asignada a ${v.lotes} lotes` : null)}
          onHistorial={(v) => hist.abrir(`Historial de la variedad ${v.nombre}`, v.id, ...v.alias.map((a) => a.id))} />
        <p className="text-xs text-tinta-500">Si dejas el código vacío al crear, se genera uno de 3 caracteres. El cultivo solo se cambia si la variedad no está asignada a lotes.</p>
      </Seccion>
      <Seccion titulo="Alias" sub="Textos con que la variedad aparece en los Excel. La importación los reconoce sin importar mayúsculas, espacios ni signos.">
        <TablaMaestro<Alias> filas={aliQ.data ?? []} clave={(a) => a.id} editable={admin}
          columnas={[
            { campo: 'variedadId', titulo: 'Variedad', tipo: 'seleccion', ancho: 'w-56', opciones: () => opcionesVar(cultivo) },
            { campo: 'valor', titulo: 'Alias', ancho: 'w-56' },
          ]}
          onGuardar={(a) => put(`${M}/alias/${a.id}`, { variedadId: a.variedadId, valor: a.valor }).then(inv)}
          onCrear={(a) => post(`${M}/alias`, { variedadId: a.variedadId, valor: a.valor }).then(inv)}
          nuevo={() => ({ id: '', valor: '', variedadId: opcionesVar(cultivo)[0]?.v ?? '', variedad: '', cultivoCodigo: cultivo })}
          textoNuevo="Agregar alias"
          onEliminar={(a) => del(`${M}/alias/${a.id}`).then(inv)}
          onHistorial={(a) => hist.abrir(`Historial del alias ${a.valor}`, a.id)}
          vacio="No hay alias en este cultivo." />
      </Seccion>
    </div>
  )
}

// ------------------------------------------------------------------ catálogos

function Catalogos({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const culQ = useCultivos()
  const cultivos = useOpcionesCultivo()
  const casasQ = useCasas()
  const porQ = useCatalogo('portainjertos')
  const sisQ = useCatalogo('sistemas')
  const hist = useHistorial()
  const catalogo = (ruta: 'portainjertos' | 'sistemas', q: typeof porQ, singular: string) => (
    <TablaMaestro<Catalogo> filas={q.data ?? []} clave={(x) => x.id} editable={admin}
      columnas={[
        { campo: 'cultivoCodigo', titulo: 'Cultivo', tipo: 'seleccion', ancho: 'w-36', opciones: () => cultivos },
        { campo: 'codigo', titulo: 'Código', ancho: 'w-36', mostrar: (x) => <span className="font-mono text-xs">{x.codigo}</span> },
        { campo: 'nombre', titulo: 'Nombre', ancho: 'w-48' },
        { campo: 'lotes', titulo: 'Lotes', soloLectura: true, derecha: true },
      ]}
      onGuardar={(x) => put(`${M}/${ruta}/${x.id}`, { cultivo: x.cultivoCodigo, codigo: x.codigo, nombre: x.nombre }).then(inv)}
      onCrear={(x) => post(`${M}/${ruta}`, { cultivo: x.cultivoCodigo, nombre: x.nombre }).then(inv)}
      nuevo={() => ({ id: '', cultivoCodigo: cultivos[0]?.v ?? '', codigo: '', nombre: '', lotes: 0 })}
      textoNuevo={`Agregar ${singular}`}
      onEliminar={(x) => del(`${M}/${ruta}/${x.id}`).then(inv)}
      bloqueoEliminar={(x) => (x.codigo === 'NO_APLICA' ? 'Valor por defecto' : x.lotes > 0 ? `Asignado a ${x.lotes} lotes` : null)}
      onHistorial={(x) => hist.abrir(`Historial de ${x.nombre}`, x.id)} />
  )
  return (
    <div className="space-y-6">
      {hist.panel}
      <Seccion titulo="Cultivos (unidades de negocio)" sub="Cada cultivo es una unidad de negocio: sus fundos y campañas cuelgan de él. El código (UVA, ARA) es la clave con que proyecciones, plantillas y factores lo identifican; por eso no se edita.">
        <TablaMaestro<Cultivo> filas={culQ.data ?? []} clave={(c) => c.codigo} editable={admin}
          columnas={[
            { campo: 'codigo', titulo: 'Código', soloLectura: true, mostrar: (c) => <span className="font-mono text-xs font-bold">{c.codigo}</span> },
            { campo: 'nombre', titulo: 'Nombre', ancho: 'w-40' },
            { campo: 'unidadComercial', titulo: 'Unidad comercial', ancho: 'w-40' },
            { campo: 'kgUnidadComercial', titulo: 'Kg por unidad', tipo: 'numero', derecha: true, ancho: 'w-24', paso: '0.01' },
            { campo: 'etiquetaSector', titulo: 'Nombre del sector', ancho: 'w-32' },
            { campo: 'fundos', titulo: 'Fundos', soloLectura: true, derecha: true },
            { campo: 'campanias', titulo: 'Campañas', soloLectura: true, derecha: true },
          ]}
          onGuardar={(c) => put(`${M}/cultivos/${c.codigo}`, c).then(inv)}
          onHistorial={(c) => hist.abrir(`Historial del cultivo ${c.nombre}`, c.id)} />
      </Seccion>
      <Seccion titulo="Casas genéticas" sub="Obtentores de las variedades. Se eligen en la pestaña Variedades.">
        <TablaMaestro<Casa> filas={casasQ.data ?? []} clave={(x) => x.id} editable={admin}
          columnas={[
            { campo: 'codigo', titulo: 'Código', ancho: 'w-28', mostrar: (x) => <span className="font-mono text-xs font-bold">{x.codigo}</span> },
            { campo: 'nombre', titulo: 'Nombre', ancho: 'w-56' },
            { campo: 'variedades', titulo: 'Variedades', soloLectura: true, derecha: true },
          ]}
          onGuardar={(x) => put(`${M}/casas-geneticas/${x.id}`, { codigo: x.codigo, nombre: x.nombre }).then(inv)}
          onCrear={(x) => post(`${M}/casas-geneticas`, { codigo: x.codigo, nombre: x.nombre }).then(inv)}
          nuevo={() => ({ id: '', codigo: '', nombre: '', variedades: 0 })}
          textoNuevo="Agregar casa genética"
          onEliminar={(x) => del(`${M}/casas-geneticas/${x.id}`).then(inv)}
          bloqueoEliminar={(x) => (x.codigo === 'ND' ? 'Valor por defecto' : x.variedades > 0 ? `Tiene ${x.variedades} variedades` : null)}
          onHistorial={(x) => hist.abrir(`Historial de ${x.nombre}`, x.id)} />
      </Seccion>
      <Seccion titulo="Portainjertos">{catalogo('portainjertos', porQ, 'portainjerto')}</Seccion>
      <Seccion titulo="Sistemas de cultivo" sub="Se asignan a cada lote (pestaña Lotes por campaña).">{catalogo('sistemas', sisQ, 'sistema')}</Seccion>
    </div>
  )
}

// ------------------------------------------------------------------ campañas

function Campanias({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const camQ = useCampanias()
  const cultivos = useOpcionesCultivo()
  const hist = useHistorial()
  return (
    <div className="space-y-3">
      {hist.panel}
      <TablaMaestro<CampaniaM> filas={camQ.data ?? []} clave={(c) => c.id} editable={admin}
        columnas={[
          { campo: 'cultivoCodigo', titulo: 'Cultivo', tipo: 'seleccion', ancho: 'w-36', opciones: () => cultivos },
          { campo: 'codigo', titulo: 'Código', ancho: 'w-28', mostrar: (c) => <b>{c.codigo}</b> },
          { campo: 'nombre', titulo: 'Nombre', ancho: 'w-48' },
          { campo: 'fechaInicio', titulo: 'Inicio', tipo: 'fecha', ancho: 'w-36' },
          { campo: 'fechaFin', titulo: 'Fin', tipo: 'fecha', ancho: 'w-36' },
          { campo: 'estado', titulo: 'Estado', tipo: 'seleccion', ancho: 'w-32', opciones: () => [{ v: 'ABIERTA', t: 'Abierta' }, { v: 'CERRADA', t: 'Cerrada' }],
            mostrar: (c) => <span className={`pill ${c.estado === 'ABIERTA' ? 'bg-hoja-100 text-hoja-700' : 'bg-gray-100 text-tinta-500'}`}>{c.estado === 'ABIERTA' ? 'Abierta' : 'Cerrada'}</span> },
          { campo: 'lotes', titulo: 'Lotes', soloLectura: true, derecha: true },
          { campo: 'haTotales', titulo: 'Ha totales', soloLectura: true, derecha: true, mostrar: (c) => ha(c.haTotales) },
          { campo: 'haProductivas', titulo: 'Ha productivas', soloLectura: true, derecha: true, mostrar: (c) => ha(c.haProductivas) },
        ]}
        onGuardar={(c) => put(`${M}/campanias/${c.id}`, { cultivo: c.cultivoCodigo, codigo: c.codigo, nombre: c.nombre, fechaInicio: c.fechaInicio, fechaFin: c.fechaFin, estado: c.estado }).then(inv)}
        onCrear={(c) => post(`${M}/campanias`, { cultivo: c.cultivoCodigo, codigo: c.codigo, nombre: c.nombre, fechaInicio: c.fechaInicio, fechaFin: c.fechaFin }).then(inv)}
        nuevo={() => ({ id: '', codigo: '', nombre: '', cultivoCodigo: cultivos[0]?.v ?? '', cultivoNombre: '', fechaInicio: '', fechaFin: '', estado: 'ABIERTA', lotes: 0, haTotales: 0, haProductivas: 0 })}
        textoNuevo="Agregar campaña"
        onHistorial={(c) => hist.abrir(`Historial de la campaña ${c.codigo} · ${c.cultivoNombre}`, c.id)} />
      <p className="text-xs text-tinta-500">El cultivo solo se puede cambiar si la campaña no tiene lotes. Una campaña cerrada no permite cambiar sus lotes.</p>
    </div>
  )
}

// ------------------------------------------------------------------ carga masiva

interface ResultadoCarga { procesados: Record<string, number>; errores: { hoja: string; fila: number; mensaje: string }[] }

function Carga({ admin }: { admin: boolean }) {
  const qc = useQueryClient()
  const cargarM = useMutation({
    mutationFn: (f: File) => { const fd = new FormData(); fd.append('archivo', f, f.name); return post<ResultadoCarga>(`${M}/cargas-masivas`, fd) },
    onSuccess: () => qc.invalidateQueries(),
  })
  return (
    <div className="max-w-3xl space-y-4">
      <div className="tarjeta space-y-3 p-5">
        <p className="text-sm">Sube un Excel con las hojas <b>lotes</b>, <b>variedades</b> y <b>alias_variedad</b>. Volver a subir el mismo archivo actualiza los datos y no duplica. En el historial solo quedan los cambios reales.</p>
        <div className="flex flex-wrap items-center gap-3">
          <button className="btn" onClick={() => descargar(`${M}/cargas-masivas/plantilla`, 'plantilla_maestro_agricola.xlsx')}>Descargar plantilla</button>
          {admin && (
            <label className="btn-primario cursor-pointer">
              Subir Excel del maestro
              <input type="file" accept=".xlsx" className="sr-only" onChange={(e) => { const f = e.target.files?.[0]; if (f) cargarM.mutate(f); e.target.value = '' }} />
            </label>
          )}
        </div>
        {!admin && <Aviso tono="uva">Necesitas el rol Admin maestro para cargar.</Aviso>}
        <p className="text-sm text-tinta-500">En la carpeta <code>samples/</code> del repositorio están los maestros de uva y arándano generados desde los forecasts actuales.</p>
        {cargarM.isPending && <p className="text-sm text-tinta-500">Cargando…</p>}
        <MensajeError error={cargarM.error} />
      </div>
      {cargarM.data && (
        <div className="tarjeta p-5 text-sm">
          <h2 className="mb-2 font-semibold">Resultado</h2>
          <ul className="flex flex-wrap gap-x-6 gap-y-1">
            {Object.entries(cargarM.data.procesados).map(([k, v]) => <li key={k}><b className="tabular-nums">{num(v)}</b> {k}</li>)}
          </ul>
          {cargarM.data.errores.length > 0 && (
            <div className="mt-3">
              <h3 className="font-semibold text-red-700">{cargarM.data.errores.length} filas con error</h3>
              <ul className="mt-1 space-y-0.5">{cargarM.data.errores.map((e, i) => <li key={i}>{e.hoja} fila {e.fila}: {e.mensaje}</li>)}</ul>
            </div>
          )}
          <p className="mt-3 text-tinta-500">Los cambios llegan a proyecciones por Kafka en unos segundos.</p>
        </div>
      )}
    </div>
  )
}

// ------------------------------------------------------------------ historial

function Cambios({ r }: { r: RegistroBitacora }) {
  const campos = r.operacion === 'MODIFICAR' ? r.campos : Object.keys(r.operacion === 'CREAR' ? r.despues : r.antes)
  return (
    <ul className="space-y-0.5">
      {campos.map((c) => (
        <li key={c} className="text-xs">
          <span className="text-tinta-500">{CAMPOS[c] ?? c}: </span>
          {r.operacion === 'MODIFICAR' ? (
            <><span className="text-red-700 line-through decoration-red-300">{limpiar(r.antes[c])}</span> → <b>{limpiar(r.despues[c])}</b></>
          ) : <span>{limpiar((r.operacion === 'CREAR' ? r.despues : r.antes)[c])}</span>}
        </li>
      ))}
    </ul>
  )
}

function TablaBitacora({ filas }: { filas: RegistroBitacora[] }) {
  if (!filas.length) return <div className="p-6 text-center text-sm text-tinta-500">Sin cambios registrados.</div>
  return (
    <table className="tabla">
      <thead><tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Registro</th><th>Cambios</th><th>Origen</th></tr></thead>
      <tbody>
        {filas.map((r) => (
          <tr key={r.id}>
            <td className="whitespace-nowrap text-xs">{fechaHora(r.fecha)}</td>
            <td className="text-xs"><b>{r.usuario}</b><div className="text-tinta-500">{r.ip || '—'}</div></td>
            <td><span className={`pill ${OPERACION[r.operacion].c}`}>{OPERACION[r.operacion].t}</span><div className="mt-0.5 text-xs text-tinta-500">{ENTIDADES[r.entidad] ?? r.entidad}</div></td>
            <td className="text-sm">{r.descripcion}</td>
            <td className="min-w-[260px]"><Cambios r={r} /></td>
            <td className="text-xs text-tinta-500">{r.origen === 'CARGA_MASIVA' ? 'Carga masiva' : 'Pantalla / API'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

function Historial() {
  const [f, setF] = useState({ entidad: '', usuario: '', desde: '', hasta: '', texto: '' })
  const [pagina, setPagina] = useState(1)
  const usuariosQ = useQuery({ queryKey: ['m-bitacora-usuarios'], queryFn: () => get<{ usuario: string; cambios: number }[]>(`${M}/bitacora/usuarios`) })
  const params = useMemo(() => new URLSearchParams(Object.entries(f).filter(([, v]) => v)).toString(), [f])
  const LIM = 50
  const q = useQuery({
    queryKey: ['m-bitacora-general', params, pagina],
    queryFn: () => get<{ total: number; filas: RegistroBitacora[] }>(`${M}/bitacora?${params}&limite=${LIM}&pagina=${pagina}`),
  })
  const cambiar = (k: keyof typeof f, v: string) => { setF({ ...f, [k]: v }); setPagina(1) }
  const paginas = Math.max(1, Math.ceil((q.data?.total ?? 0) / LIM))
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-3">
        <label className="campo"><span>Qué cambió</span>
          <select className="input" value={f.entidad} onChange={(e) => cambiar('entidad', e.target.value)}>
            <option value="">Todo</option>{Object.entries(ENTIDADES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
        <label className="campo"><span>Usuario</span>
          <select className="input" value={f.usuario} onChange={(e) => cambiar('usuario', e.target.value)}>
            <option value="">Todos</option>{usuariosQ.data?.map((u) => <option key={u.usuario} value={u.usuario}>{u.usuario} ({num(u.cambios)})</option>)}
          </select>
        </label>
        <label className="campo"><span>Desde</span><input type="date" className="input" value={f.desde} onChange={(e) => cambiar('desde', e.target.value)} /></label>
        <label className="campo"><span>Hasta</span><input type="date" className="input" value={f.hasta} onChange={(e) => cambiar('hasta', e.target.value)} /></label>
        <label className="campo"><span>Buscar</span><input className="input" placeholder="CH01, Challapampa, Sweet Globe…" value={f.texto} onChange={(e) => cambiar('texto', e.target.value)} /></label>
        <span className="pb-1.5 text-sm text-tinta-500">{q.data ? `${num(q.data.total)} cambios` : ''}</span>
      </div>
      <MensajeError error={q.error} />
      <div className="tarjeta overflow-x-auto">{q.isLoading ? <Cargando /> : q.data && <TablaBitacora filas={q.data.filas} />}</div>
      {paginas > 1 && (
        <div className="flex items-center justify-end gap-2 text-sm">
          <button className="btn btn-sm" disabled={pagina <= 1} onClick={() => setPagina(pagina - 1)}>Anterior</button>
          <span>Página {pagina} de {paginas}</span>
          <button className="btn btn-sm" disabled={pagina >= paginas} onClick={() => setPagina(pagina + 1)}>Siguiente</button>
        </div>
      )}
      <p className="text-xs text-tinta-500">El historial no se puede editar ni borrar desde la aplicación. Guarda el valor anterior y el nuevo de cada campo, el usuario de Keycloak y la IP de origen.</p>
    </div>
  )
}
