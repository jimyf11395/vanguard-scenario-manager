import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import { descargar, get, post, MO, type CampaniaMO, type ValidacionMO } from '../lib/api'
import { fecha, num, semanaIso } from '../lib/formato'
import { Aviso, Cargando, MensajeError, Segmentos, Titulo } from '../components/ui'
import BarrasApiladas, { COLORES_LABOR } from '../components/BarrasApiladas'

/** Carga de proyección de mano de obra: plantilla → validar (sin guardar) → guardar en borrador. */
export default function CargarManoObra() {
  const nav = useNavigate()
  const [params] = useSearchParams()
  const camQ = useQuery({ queryKey: ['mo-campanias'], queryFn: () => get<CampaniaMO[]>(`${MO}/campanias`) })
  const [campania, setCampania] = useState(params.get('campania') ?? '')
  const [archivo, setArchivo] = useState<File | null>(null)
  const [tipo, setTipo] = useState<'FORECAST' | 'PRESUPUESTO'>('FORECAST')
  const [corte, setCorte] = useState(new Date().toISOString().slice(0, 10))
  const [origen, setOrigen] = useState('')
  useEffect(() => { if (!campania && camQ.data?.length) setCampania(camQ.data[0].id) }, [camQ.data, campania])
  const cam = camQ.data?.find((c) => c.id === campania)

  const formulario = (f: File, extra: Record<string, string> = {}) => {
    const fd = new FormData()
    fd.append('archivo', f, f.name)
    fd.append('campania', campania)
    Object.entries(extra).forEach(([k, v]) => fd.append(k, v))
    return fd
  }
  const validarM = useMutation({ mutationFn: (f: File) => post<ValidacionMO>(`${MO}/proyecciones/validar`, formulario(f)) })
  const guardarM = useMutation({
    mutationFn: () => post<{ id: string }>(`${MO}/proyecciones`, formulario(archivo!, { tipo, fechaCorte: corte, nombreOrigen: origen })),
    onSuccess: (r) => nav(`/mano-obra/proyecciones/${r.id}`),
  })
  // si cambia la campaña, la validación anterior ya no aplica
  useEffect(() => { if (archivo) validarM.mutate(archivo) }, [campania]) // eslint-disable-line react-hooks/exhaustive-deps

  const v = validarM.data
  const series = useMemo(() => (v?.series ?? []).map((s, i) => ({ nombre: s.labor, color: COLORES_LABOR[i % COLORES_LABOR.length], valores: s.valores })), [v])

  if (camQ.isLoading) return <Cargando />
  return (
    <div className="max-w-5xl">
      <Titulo titulo="Cargar proyección de mano de obra" sub="Se valida contra el catálogo de labores y los lotes de la campaña antes de guardar nada." />
      <MensajeError error={camQ.error} />
      {camQ.data?.length === 0 && <Aviso>Aún no llegan campañas del maestro agrícola. Configura las campañas en Maestros → Agrícola.</Aviso>}
      <ol className="space-y-4">
        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">1 · Campaña y plantilla</h2>
          <div className="flex flex-wrap items-end gap-4">
            <label className="campo">
              <span>Campaña</span>
              <select className="input min-w-[260px]" value={campania} onChange={(e) => setCampania(e.target.value)}>
                {camQ.data?.map((c) => <option key={c.id} value={c.id}>{c.cultivoNombre} · {c.nombre || c.codigo}</option>)}
              </select>
            </label>
            {cam && <button className="btn" onClick={() => descargar(`${MO}/plantilla?campania=${cam.id}`, 'plantilla_mano_obra.xlsx')}>Descargar plantilla de {cam.cultivoNombre.toLowerCase()} {cam.codigo}</button>}
          </div>
          {cam && (
            <p className="mt-2 text-sm text-tinta-500">
              La plantilla trae una fila por labor de campo y lote ({cam.lotes} lotes), una fila por labor de packing y una columna por semana
              ({fecha(cam.fechaInicio)} a {fecha(cam.fechaFin)}). Escribe los jornales de cada semana; las filas vacías se ignoran.
            </p>
          )}
        </li>

        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">2 · Archivo</h2>
          <input type="file" accept=".xlsx,.xlsm" className="block text-sm"
            onChange={(e) => { const f = e.target.files?.[0] ?? null; setArchivo(f); validarM.reset(); if (f) { validarM.mutate(f); setOrigen(f.name.replace(/\.xls[xm]$/i, '')) } }} />
          {validarM.isPending && <p className="mt-2 text-sm text-tinta-500">Leyendo y validando…</p>}
          <div className="mt-2"><MensajeError error={validarM.error} /></div>
          {v && (
            <div className="mt-4 space-y-4">
              <dl className="grid grid-cols-2 gap-3 sm:grid-cols-5">
                {[
                  ['Filas con datos', num(v.filas)], ['Filas válidas', num(v.filasValidas)], ['Lotes', num(v.lotes)],
                  [`Total ${v.unidad.toLowerCase()}`, num(v.total)], ['Errores / advert.', `${v.errores} / ${v.advertencias}`],
                ].map(([t, x]) => (
                  <div key={t} className="rounded-lg bg-fondo px-3 py-2"><dt className="eyebrow">{t}</dt><dd className="font-titulo text-lg font-semibold text-tinta-900">{x}</dd></div>
                ))}
              </dl>
              {v.errores > 0
                ? <Aviso>Hay {v.errores} errores. Corrige el Excel y vuelve a subirlo; no se puede guardar con errores.</Aviso>
                : <Aviso tono="hoja">El archivo es válido (hoja «{v.hoja}»). Revisa la curva y guarda.</Aviso>}
              {v.semanas.length > 0 && (
                <BarrasApiladas etiquetas={v.semanas.map((s) => `S${semanaIso(s)}`)} detalle={v.semanas.map((s) => `Semana ${semanaIso(s)} · ${fecha(s)}`)}
                  series={series} unidad={v.unidad} alto={280} />
              )}
              {v.mensajes.length > 0 && (
                <div className="max-h-72 overflow-auto rounded-lg border border-linea">
                  <table className="tabla">
                    <thead><tr><th className="w-16">Fila</th><th className="w-28">Nivel</th><th>Detalle</th></tr></thead>
                    <tbody>
                      {v.mensajes.map((m, i) => (
                        <tr key={i}>
                          <td>{m.fila || '—'}</td>
                          <td><span className={`pill ${m.nivel === 'ERROR' ? 'bg-red-100 text-red-800' : 'bg-ambar-100 text-ambar-700'}`}>{m.nivel === 'ERROR' ? 'Error' : 'Advertencia'}</span></td>
                          <td>{m.texto}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}
        </li>

        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">3 · Versión</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="campo"><span>Tipo</span>
              <Segmentos etiqueta="Tipo" valor={tipo} onChange={setTipo} opciones={[{ v: 'FORECAST', t: 'Forecast' }, { v: 'PRESUPUESTO', t: 'Presupuesto' }]} />
            </div>
            <label className="campo"><span>Fecha de corte</span>
              <input type="date" className="input" value={corte} onChange={(e) => setCorte(e.target.value)} />
            </label>
            <label className="campo"><span>Nombre en el Excel</span>
              <input className="input" value={origen} onChange={(e) => setOrigen(e.target.value)} placeholder="MO FC NOV…" />
            </label>
          </div>
          <p className="mt-2 text-sm text-tinta-500">
            Nombre estándar: <b>{tipo === 'PRESUPUESTO' ? 'PPTO' : 'FC'} {corte.slice(0, 7)} v1</b> (la versión sube si ya existe uno con el mismo corte).
          </p>
        </li>
      </ol>
      <div className="mt-4 flex items-center gap-3">
        <button className="btn-primario" disabled={!archivo || !v || v.errores > 0 || guardarM.isPending || validarM.isPending} onClick={() => guardarM.mutate()}>
          {guardarM.isPending ? 'Guardando…' : 'Guardar proyección'}
        </button>
        <span className="text-sm text-tinta-500">Se guarda como borrador. Un aprobador la publica.</span>
      </div>
      <div className="mt-3"><MensajeError error={guardarM.error} /></div>
    </div>
  )
}
