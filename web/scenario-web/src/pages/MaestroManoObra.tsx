import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { del, get, post, put, MO } from '../lib/api'
import { fechaHora } from '../lib/formato'
import { tieneRol, ROL } from '../lib/auth'
import { Aviso, Cargando, MensajeError, Segmentos, Titulo } from '../components/ui'
import TablaMaestro from '../components/TablaMaestro'

interface Area { id: string; codigo: string; nombre: string; usaLote: boolean; labores: number }
interface Labor { id: string; codigo: string; nombre: string; areaId: string; area: string; usaLote: boolean; unidadRendimiento: string; descripcion: string; modificadoPor: string; modificadoEn: string }
interface Registro { id: string; fecha: string; usuario: string; operacion: string; entidad: string; descripcion: string; antes: Record<string, string>; despues: Record<string, string>; campos: string[] }

type Pestania = 'labores' | 'areas' | 'historial'

export default function MaestroManoObra() {
  const [tab, setTab] = useState<Pestania>('labores')
  const admin = tieneRol(ROL.adminManoObra)
  return (
    <div>
      <Titulo titulo="Maestro de mano de obra" sub="Labores y áreas que se usan en las proyecciones de mano de obra. Los fundos y lotes se toman del maestro agrícola." />
      {!admin && <div className="mb-4"><Aviso tono="uva">Vista de consulta. Solo el rol Admin mano de obra puede modificar los catálogos.</Aviso></div>}
      <div className="mb-5"><Segmentos etiqueta="Sección" valor={tab} onChange={setTab} opciones={[
        { v: 'labores', t: 'Labores' }, { v: 'areas', t: 'Áreas' }, { v: 'historial', t: 'Historial' },
      ]} /></div>
      {tab === 'labores' && <Labores admin={admin} />}
      {tab === 'areas' && <Areas admin={admin} />}
      {tab === 'historial' && <Historial />}
    </div>
  )
}

function useInvalidar() {
  const qc = useQueryClient()
  return () => qc.invalidateQueries({ predicate: (q) => String(q.queryKey[0]).startsWith('mo-') })
}

function Labores({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const labQ = useQuery({ queryKey: ['mo-labores'], queryFn: () => get<Labor[]>(`${MO}/labores`) })
  const areQ = useQuery({ queryKey: ['mo-areas'], queryFn: () => get<Area[]>(`${MO}/areas`) })
  const [area, setArea] = useState('*')
  const areas = (areQ.data ?? []).map((a) => ({ v: a.id, t: a.nombre }))
  const filas = (labQ.data ?? []).filter((l) => area === '*' || l.areaId === area)
  if (labQ.isLoading) return <Cargando />
  const cuerpo = (l: Labor) => ({ areaId: l.areaId, codigo: l.codigo, nombre: l.nombre, unidadRendimiento: l.unidadRendimiento ?? '', descripcion: l.descripcion ?? '' })
  return (
    <div className="space-y-3">
      <Segmentos etiqueta="Área" valor={area} onChange={setArea} opciones={[{ v: '*', t: 'Todas' }, ...areas]} />
      <MensajeError error={labQ.error} />
      <TablaMaestro<Labor> filas={filas} clave={(l) => l.id} editable={admin}
        columnas={[
          { campo: 'areaId', titulo: 'Área', tipo: 'seleccion', ancho: 'w-36', opciones: () => areas },
          { campo: 'codigo', titulo: 'Código', ancho: 'w-24', mostrar: (l) => <span className="font-mono text-xs font-bold">{l.codigo}</span> },
          { campo: 'nombre', titulo: 'Labor', ancho: 'w-44', mostrar: (l) => <b>{l.nombre}</b> },
          { campo: 'unidadRendimiento', titulo: 'Unidad de avance', ancho: 'w-32' },
          { campo: 'descripcion', titulo: 'Descripción', ancho: 'w-72' },
          { campo: 'usaLote', titulo: 'Se asigna a', soloLectura: true, mostrar: (l) => (l.usaLote ? 'Lote' : 'Planta de packing') },
          { campo: 'modificadoEn', titulo: 'Modificado', soloLectura: true, mostrar: (l) => <span className="text-xs text-tinta-500">{l.modificadoPor} · {fechaHora(l.modificadoEn)}</span> },
        ]}
        onGuardar={(l) => put(`${MO}/labores/${l.id}`, cuerpo(l)).then(inv)}
        onCrear={(l) => post(`${MO}/labores`, cuerpo(l)).then(inv)}
        nuevo={() => ({ id: '', codigo: '', nombre: '', areaId: area !== '*' ? area : areas[0]?.v ?? '', area: '', usaLote: true, unidadRendimiento: '', descripcion: '', modificadoPor: '', modificadoEn: '' })}
        textoNuevo="Agregar labor"
        onEliminar={(l) => del(`${MO}/labores/${l.id}`).then(inv)} />
      <p className="text-xs text-tinta-500">La unidad de avance (plantas, kg, cajas) es la que se usará para el rendimiento por jornal en la proyección de mano de obra.</p>
    </div>
  )
}

function Areas({ admin }: { admin: boolean }) {
  const inv = useInvalidar()
  const q = useQuery({ queryKey: ['mo-areas'], queryFn: () => get<Area[]>(`${MO}/areas`) })
  if (q.isLoading) return <Cargando />
  return (
    <TablaMaestro<Area> filas={q.data ?? []} clave={(a) => a.id} editable={admin}
      columnas={[
        { campo: 'codigo', titulo: 'Código', ancho: 'w-24', mostrar: (a) => <span className="font-mono text-xs font-bold">{a.codigo}</span> },
        { campo: 'nombre', titulo: 'Área', ancho: 'w-48', mostrar: (a) => <b>{a.nombre}</b> },
        { campo: 'usaLote', titulo: 'Labores por lote', tipo: 'si_no' },
        { campo: 'labores', titulo: 'Labores', soloLectura: true, derecha: true },
      ]}
      onGuardar={(a) => put(`${MO}/areas/${a.id}`, { codigo: a.codigo, nombre: a.nombre, usaLote: a.usaLote }).then(inv)}
      onCrear={(a) => post(`${MO}/areas`, { codigo: a.codigo, nombre: a.nombre, usaLote: a.usaLote }).then(inv)}
      nuevo={() => ({ id: '', codigo: '', nombre: '', usaLote: true, labores: 0 })}
      textoNuevo="Agregar área"
      onEliminar={(a) => del(`${MO}/areas/${a.id}`).then(inv)}
      bloqueoEliminar={(a) => (a.labores > 0 ? `Tiene ${a.labores} labores` : null)} />
  )
}

function Historial() {
  const q = useQuery({ queryKey: ['mo-bitacora'], queryFn: () => get<Registro[]>(`${MO}/bitacora`) })
  if (q.isLoading) return <Cargando />
  if (!q.data?.length) return <div className="tarjeta p-6 text-center text-sm text-tinta-500">Sin cambios en el maestro de mano de obra ni en las proyecciones.</div>
  return (
    <div className="tarjeta overflow-x-auto">
      <table className="tabla">
        <thead><tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Registro</th><th>Cambios</th></tr></thead>
        <tbody>
          {q.data.map((r) => (
            <tr key={r.id}>
              <td className="whitespace-nowrap text-xs">{fechaHora(r.fecha)}</td><td className="text-xs font-bold">{r.usuario}</td>
              <td className="text-xs">{{ CREAR: 'Creado', MODIFICAR: 'Modificado', ELIMINAR: 'Eliminado' }[r.operacion] ?? r.operacion}</td>
              <td>{r.descripcion}</td>
              <td className="text-xs">{(r.operacion === 'MODIFICAR' ? r.campos : Object.keys(r.operacion === 'CREAR' ? r.despues : r.antes)).map((c) => (
                <div key={c}><span className="text-tinta-500">{c}: </span>{r.operacion === 'MODIFICAR' ? <><span className="text-red-700 line-through">{r.antes[c] || '—'}</span> → <b>{r.despues[c] || '—'}</b></> : (r.operacion === 'CREAR' ? r.despues : r.antes)[c]}</div>
              ))}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
