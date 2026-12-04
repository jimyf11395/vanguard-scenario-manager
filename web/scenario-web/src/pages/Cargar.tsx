import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery } from '@tanstack/react-query'
import { descargar, get, post, P, type Campania, type Importacion, type Plantilla } from '../lib/api'
import { num } from '../lib/formato'
import { Aviso, Cargando, MensajeError, Segmentos, Titulo } from '../components/ui'

interface ArchivoSubido { archivoId: string; nombre: string; tamanioBytes: number; hojas: string[] }

export default function Cargar() {
  const nav = useNavigate()
  const [params] = useSearchParams()
  const camQ = useQuery({ queryKey: ['campanias-proy'], queryFn: () => get<Campania[]>(`${P}/campanias`) })
  const plaQ = useQuery({ queryKey: ['plantillas'], queryFn: () => get<Plantilla[]>(`${P}/plantillas`) })
  const [campania, setCampania] = useState(params.get('campania') ?? '')
  const [plantilla, setPlantilla] = useState('')
  const [archivo, setArchivo] = useState<ArchivoSubido | null>(null)
  const [hoja, setHoja] = useState('')
  const [tipo, setTipo] = useState<'FORECAST' | 'PRESUPUESTO'>('FORECAST')
  const [corte, setCorte] = useState(new Date().toISOString().slice(0, 10))
  const [origen, setOrigen] = useState('')

  useEffect(() => { if (!campania && camQ.data?.length) setCampania(camQ.data[0].id) }, [camQ.data, campania])
  const cam = camQ.data?.find((c) => c.id === campania)
  const plantillas = useMemo(() => (plaQ.data ?? []).filter((p) => !cam || p.cultivo === 'TODOS' || p.cultivo === cam.cultivoCodigo), [plaQ.data, cam])
  useEffect(() => {
    if (plantillas.length && !plantillas.some((p) => p.codigo === plantilla)) setPlantilla(plantillas.find((p) => p.cultivo !== 'TODOS')?.codigo ?? plantillas[0].codigo)
  }, [plantillas, plantilla])
  const pla = plantillas.find((p) => p.codigo === plantilla)

  const subirM = useMutation({
    mutationFn: (f: File) => {
      const fd = new FormData()
      fd.append('archivo', f, f.name)
      return post<ArchivoSubido>(`${P}/archivos`, fd)
    },
    onSuccess: (a) => {
      setArchivo(a)
      const sug = pla?.hojaSugerida
      const h = a.hojas.includes(sug ?? '') ? sug! : a.hojas[0]
      setHoja(h)
      setOrigen(h)
    },
  })
  const procesarM = useMutation({
    mutationFn: () => post<Importacion>(`${P}/importaciones`, { archivoId: archivo!.archivoId, plantilla, hoja, campaniaId: campania, tipo, fechaCorte: corte, nombreOrigen: origen }),
    onSuccess: (imp) => nav(`/agricola/importaciones/${imp.id}`),
  })

  if (camQ.isLoading || plaQ.isLoading) return <Cargando />
  return (
    <div className="max-w-3xl">
      <Titulo titulo="Cargar proyección" sub="Sube el Excel tal como lo usas hoy. Se valida contra el maestro antes de guardar nada." />
      <MensajeError error={camQ.error ?? plaQ.error} />
      <ol className="space-y-4">
        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">1 · Campaña y formato</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="campo">
              <span>Campaña</span>
              <select className="input" value={campania} onChange={(e) => setCampania(e.target.value)}>
                {camQ.data?.map((c) => <option key={c.id} value={c.id}>{c.cultivoNombre} · {c.nombre || c.codigo}</option>)}
              </select>
            </label>
            <label className="campo">
              <span>Formato del Excel</span>
              <select className="input" value={plantilla} onChange={(e) => setPlantilla(e.target.value)}>
                {plantillas.map((p) => <option key={p.codigo} value={p.codigo}>{p.nombre}</option>)}
              </select>
            </label>
          </div>
          {pla && <p className="mt-2 text-sm text-tinta-500">{pla.descripcion}</p>}
          {cam && (
            <button className="btn mt-3" onClick={() => descargar(`${P}/plantillas/ESTANDAR_V1/descargar?campania=${cam.id}`, 'plantilla_estandar.xlsx')}>
              Descargar plantilla estándar con los lotes de {cam.cultivoNombre.toLowerCase()} {cam.codigo}
            </button>
          )}
        </li>

        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">2 · Archivo</h2>
          <input type="file" accept=".xlsx" className="block text-sm" onChange={(e) => { const f = e.target.files?.[0]; setArchivo(null); if (f) subirM.mutate(f) }} />
          {subirM.isPending && <p className="mt-2 text-sm text-tinta-500">Subiendo…</p>}
          <div className="mt-2"><MensajeError error={subirM.error} /></div>
          {archivo && (
            <div className="mt-3 grid gap-4 sm:grid-cols-2">
              <p className="text-sm sm:col-span-2"><b>{archivo.nombre}</b> · {num(archivo.tamanioBytes / 1024)} KB · {archivo.hojas.length} hojas</p>
              <label className="campo">
                <span>Hoja a importar</span>
                <select className="input" value={hoja} onChange={(e) => { setHoja(e.target.value); setOrigen(e.target.value) }}>
                  {archivo.hojas.map((h) => <option key={h}>{h}</option>)}
                </select>
              </label>
            </div>
          )}
        </li>

        <li className="tarjeta p-4">
          <h2 className="mb-3 text-sm font-semibold">3 · Escenario</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="campo"><span>Tipo</span>
              <Segmentos etiqueta="Tipo" valor={tipo} onChange={setTipo} opciones={[{ v: 'FORECAST', t: 'Forecast' }, { v: 'PRESUPUESTO', t: 'Presupuesto' }]} />
            </div>
            <label className="campo"><span>Fecha de corte</span>
              <input type="date" className="input" value={corte} onChange={(e) => setCorte(e.target.value)} />
            </label>
            <label className="campo"><span>Nombre en el Excel</span>
              <input className="input" value={origen} onChange={(e) => setOrigen(e.target.value)} placeholder="FC OCT, V9.0…" />
            </label>
          </div>
          <p className="mt-2 text-sm text-tinta-500">
            El nombre estándar se genera solo: <b>{tipo === 'PRESUPUESTO' ? 'PPTO' : 'FC'} {corte.slice(0, 7)} v1</b> (la versión sube si ya existe uno con el mismo corte).
          </p>
        </li>
      </ol>
      <div className="mt-4 flex items-center gap-3">
        <button className="btn-primario" disabled={!archivo || !hoja || !campania || procesarM.isPending} onClick={() => procesarM.mutate()}>
          {procesarM.isPending ? 'Leyendo y validando…' : 'Leer y validar'}
        </button>
        <span className="text-sm text-tinta-500">Nada se guarda en el escenario hasta que confirmes la revisión.</span>
      </div>
      <div className="mt-3"><MensajeError error={procesarM.error} /></div>
      {cam && cam.lotes === 0 && <div className="mt-3"><Aviso>La campaña no tiene lotes en el maestro. Configúralos antes de cargar.</Aviso></div>}
    </div>
  )
}
