import { keycloak } from './auth'

export class ApiError extends Error {
  constructor(public status: number, mensaje: string) {
    super(mensaje)
  }
}

async function solicitar(ruta: string, init: RequestInit = {}): Promise<Response> {
  await keycloak.updateToken(30).catch(() => keycloak.login())
  const headers = new Headers(init.headers)
  headers.set('Authorization', `Bearer ${keycloak.token}`)
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  const r = await fetch(ruta, { ...init, headers })
  if (!r.ok) {
    let mensaje = `Error ${r.status}`
    try {
      const j = await r.json()
      if (j?.mensaje) mensaje = j.mensaje
    } catch {
      /* respuesta sin JSON */
    }
    if (r.status === 403) mensaje = 'Tu usuario no tiene permiso para esta acción.'
    throw new ApiError(r.status, mensaje)
  }
  return r
}

export async function get<T>(ruta: string): Promise<T> {
  const r = await solicitar(ruta)
  return r.json() as Promise<T>
}

export async function post<T>(ruta: string, body?: unknown): Promise<T> {
  const r = await solicitar(ruta, {
    method: 'POST',
    body: body instanceof FormData ? body : body === undefined ? undefined : JSON.stringify(body),
  })
  const txt = await r.text()
  return (txt ? JSON.parse(txt) : undefined) as T
}

export async function put<T>(ruta: string, body: unknown): Promise<T> {
  const r = await solicitar(ruta, { method: 'PUT', body: JSON.stringify(body) })
  const txt = await r.text()
  return (txt ? JSON.parse(txt) : undefined) as T
}

export async function del(ruta: string): Promise<void> {
  await solicitar(ruta, { method: 'DELETE' })
}

/** Descarga un archivo autenticado (Excel) y lo guarda con el nombre que manda el servidor. */
export async function descargar(ruta: string, nombrePorDefecto: string): Promise<void> {
  const r = await solicitar(ruta)
  const blob = await r.blob()
  const cd = r.headers.get('Content-Disposition') ?? ''
  const m = /filename="([^"]+)"/.exec(cd)
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = m?.[1] ?? nombrePorDefecto
  a.click()
  URL.revokeObjectURL(a.href)
}

export const M = '/api/maestro'
export const P = '/api/proyecciones'
export const MO = '/api/mano-obra'

// ------------------------------------------------------------------ tipos

export interface Campania {
  id: string
  codigo: string
  nombre: string
  cultivoCodigo: string
  cultivoNombre: string
  unidadNegocio: string
  fechaInicio: string
  fechaFin: string
  unidadComercial: string
  kgUnidadComercial: number
  etiquetaSector: string
  lotes: number
}

export interface Escenario {
  id: string
  campaniaId: string
  tipo: 'PRESUPUESTO' | 'FORECAST'
  fechaCorte: string
  version: number
  nombre: string
  nombreOrigen: string
  estado: 'BORRADOR' | 'VALIDADO' | 'PUBLICADO' | 'ARCHIVADO'
  etapaBase: string
  creadoPor: string
  creadoEn: string
  modificadoPor: string
  modificadoEn: string
  cultivoCodigo: string
  cultivoNombre: string
  campaniaCodigo: string
  unidadNegocio: string
  totalKgBase: number
  totalKgExportable: number | null
  lotes: number
  ajustes: number
  importacionId: string | null
  historial?: { desde: string; hacia: string; comentario: string; usuario: string; fecha: string }[]
}

export interface Grupo {
  fundo: string
  sector: string
  variedad: string
  anio: number
  lotes: number
  original: number[]
  ajustado: number[]
  /** Diferencia por semana que aportan los factores externos (ajustado − curva con solo ajustes manuales). */
  factores?: number[]
}

export interface AjusteServidor {
  orden: number
  tipo: 'DESPLAZAMIENTO' | 'ESCALA' | 'PUNTO' | 'RESTABLECER'
  filtro: Record<string, string | number>
  semana: string
  valor: number
  comentario: string
  usuario: string
  fecha: string
}

export interface Curva {
  escenario: Escenario
  campania: Campania
  etapas: { codigo: string; nombre: string; factor: number }[]
  semanas: string[]
  grupos: Grupo[]
  ajustes: AjusteServidor[]
  factores: FactorServidor[]
}

// ------------------------------------------------------------------ factores externos e IA

export type TipoFactor = 'CLIMA' | 'ENOS' | 'HUELGA' | 'PODA' | 'SANIDAD' | 'MANO_OBRA' | 'LOGISTICA' | 'HIDRICO' | 'OTRO'

export interface ParametrosFactor {
  volumenPct?: number
  dias?: number
  capacidadPct?: number
  recuperaPct?: number
  semanasRecuperacion?: number
  /** Solo PODA: días por lote (id del lote por campaña) y la nueva fecha indicada. */
  lotes?: Record<string, number>
  fechas?: Record<string, string>
}

/** Lo que se envía para crear o cambiar un factor. */
export interface NuevoFactor {
  tipo: TipoFactor
  subtipo: string
  intensidad: string
  nombre: string
  descripcion: string
  alcance: { fundo: string; sector: string; variedad: string; anio: string }
  desde: string | null
  hasta: string | null
  probabilidad: number
  parametros: ParametrosFactor
  origen?: 'MANUAL' | 'IA'
  sugerenciaId?: string | null
  fuente: string
  activo: boolean
}

export interface FactorServidor extends Omit<NuevoFactor, 'alcance'> {
  id: string
  orden: number
  alcance: Record<string, string>
  origen: 'MANUAL' | 'IA'
  usuario: string
  fecha: string
  impactoKg: number
  impactoPct: number
  kgMovidos: number
  impactoSemanal: number[]
}

export interface SubtipoFactor {
  codigo: string
  nombre: string
  descripcion: string
  probabilidad: number
  valores: Record<string, Record<string, ParametrosFactor>>
}

export interface TipoCatalogo {
  codigo: TipoFactor
  nombre: string
  descripcion: string
  efectos: string[]
  subtipos: SubtipoFactor[]
}

export interface LoteFactor {
  id: string
  fundo: string
  sector: string
  lote: string
  variedad: string
  anio: number
  ha: number
  poda: string | null
  cianamida: string | null
  inicioCosecha: string | null
  kg: number
}

export interface ContextoFactores {
  cultivo: string
  catalogo: TipoCatalogo[]
  lotes: LoteFactor[]
  ia: { habilitada: boolean; modelo: string; modeloAvanzado: string; busquedaWeb: boolean }
}

export interface SimulacionFactores {
  semanas: string[]
  sinFactores: number[]
  actual: number[]
  propuesta: number[]
  impactos: { indice: number; impactoKg: number; impactoPct: number; kgMovidos: number }[]
  errores: string[]
}

export interface PropuestaIa {
  factor: NuevoFactor
  justificacion: string
  confianza: 'ALTA' | 'MEDIA' | 'BAJA'
  avisos: string[]
  invalida?: boolean
  impactoKg?: number
  impactoPct?: number
  kgMovidos?: number
}

export interface SugerenciaIa {
  sugerenciaId: string
  modelo: string
  /** true si se respondió con el modelo avanzado (Opus). */
  avanzado: boolean
  resumen: string
  supuestos: string[]
  riesgosNoModelados: string[]
  investigacion: string
  propuestas: PropuestaIa[]
  simulacion: SimulacionFactores
}

export interface ConsultaIaHistorial {
  id: string
  consulta: string
  busquedaWeb: boolean
  modelo: string
  estado: 'OK' | 'ERROR' | 'RECHAZADA'
  error: string
  resumen: string | null
  usuario: string
  fecha: string
  tokensEntrada: number
  tokensSalida: number
}

export interface Importacion {
  id: string
  escenarioId: string
  hoja: string
  estado: 'VALIDADA' | 'CONFIRMADA' | 'DESCARTADA'
  filasTotal: number
  filasOk: number
  filasAdvertencia: number
  filasError: number
  lotesSinProyeccion: number
  plantilla: string
  plantillaNombre: string
  archivo: string
  cargadoPor: string
  cargadoEn: string
  totalKg: number
  escenario: Escenario
}

export interface FilaImportacion {
  fila: number
  fundo: string
  sector: string
  lote: string
  variedad: string
  severidad: 'OK' | 'ADVERTENCIA' | 'ERROR'
  mensajes: { nivel: string; texto: string }[]
  eventos: Record<string, { fecha: string; origen: string }>
  totalKg: number
}

export interface Plantilla {
  codigo: string
  nombre: string
  cultivo: string
  etapa: string
  unidad: string
  hojaSugerida: string
  descripcion: string
}

// ------------------------------------------------------------------ mano de obra

export interface CampaniaMO {
  id: string
  codigo: string
  nombre: string
  cultivoCodigo: string
  cultivoNombre: string
  fechaInicio: string
  fechaFin: string
  etiquetaSector: string
  lotes: number
}

export interface ProyeccionMO {
  id: string
  campaniaId: string
  campaniaCodigo: string
  cultivoCodigo: string
  cultivoNombre: string
  tipo: 'FORECAST' | 'PRESUPUESTO'
  fechaCorte: string
  version: number
  nombre: string
  nombreOrigen: string
  estado: 'BORRADOR' | 'PUBLICADO' | 'ARCHIVADO'
  unidad: 'JORNALES' | 'PERSONAS'
  archivo: string
  hoja: string
  comentario: string
  creadoPor: string
  creadoEn: string
  modificadoPor: string
  modificadoEn: string
  total: number
  lotes: number
  labores: number
  desde: string | null
  hasta: string | null
}

export interface SerieLaborMO { laborId: string; codigo: string; labor: string; area: string; valores: number[] }

export interface ValidacionMO {
  hoja: string
  unidad: string
  filas: number
  filasValidas: number
  lotes: number
  errores: number
  advertencias: number
  total: number
  semanas: string[]
  series: SerieLaborMO[]
  mensajes: { fila: number; nivel: 'ERROR' | 'ADVERTENCIA'; texto: string }[]
}

export interface FilaDetalleMO {
  laborId: string
  codigo: string
  labor: string
  area: string
  usaLote: boolean
  unidadAvance: string
  fundoCodigo: string
  fundo: string
  sector: string
  lote: string
  ha: number
  valores: number[]
}

export interface DetalleMO {
  proyeccion: ProyeccionMO
  campania: CampaniaMO
  semanas: string[]
  filas: FilaDetalleMO[]
}
