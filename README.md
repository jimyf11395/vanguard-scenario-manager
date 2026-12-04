# Vanguard Scenario Manager · MVP

Aplicación para cargar proyecciones de uva y arándano desde Excel, validarlas contra un maestro agrícola,
compararlas contra proyecciones anteriores, ajustarlas en un simulador de curvas y publicarlas.

Alineada a:
- *Arquitectura TI: Lineamientos del Stack Tecnológico Corporativo v2* (Java 21 + Quarkus, React + TS, PostgreSQL + Flyway, Kafka, Keycloak, Traefik, Docker).
- *Lineamientos de Buenas Prácticas y Nomenclatura para Objetos de BD Relacionales v1.0* (schemas `sch_`, tablas `tm_/tt_/tx_/ta_`, columnas `<tabla>_<tipo>_<campo>`, UUID v7, auditoría, eliminación lógica, `COMMENT ON`).

## Línea gráfica

Sigue a vanguardteam.com: logo oficial, azul acero `#558BA5`, petróleo `#30586A`, pizarra `#3C4651`, celeste `#E5ECF4`,
títulos en Poppins y texto en Lato, botones en píldora. Las series del gráfico usan una paleta validada para daltonismo
derivada de la marca (`#2B83B5` borrador, `#E08A3C`, `#8E5FA8`, `#2F9C77`).

## Componentes

| Componente | Tecnología | Ruta en el gateway |
|---|---|---|
| `scenario-web` | React 19, TypeScript, Vite, Tailwind, ECharts, keycloak-js | `/` |
| `maestro-service` | Java 21, Quarkus 3.27 LTS, PostgreSQL `bd_maestro_agricola_dev` | `/api/maestro` |
| `proyecciones-service` | Java 21, Quarkus 3.27 LTS, PostgreSQL `bd_proyeccion_dev`, Apache POI | `/api/proyecciones` |
| `mano-obra-service` | Java 21, Quarkus 3.27 LTS, PostgreSQL `bd_mano_obra_dev`, Apache POI | `/api/mano-obra` |
| Kafka (KRaft) | réplica del maestro y evento de escenario publicado | interno |
| Keycloak 26 | realm `vanguard`, cliente público `scenario-web` (PKCE) | `/auth` |
| Traefik 3 | punto único de entrada | `:8090` (dashboard `:8091`) |

Cada servicio es dueño de su base. Proyecciones nunca lee la base del maestro: mantiene una réplica en
`sch_replica` alimentada por los tópicos compactados `maestro.*.cambiado.v1` (patrón outbox en el maestro).

## Levantar

```bash
cp .env.example .env        # y cambia las contraseñas
docker compose up -d --build
```

Abre http://localhost:8090. Usuarios de desarrollo (realm `vanguard`):

| Usuario | Clave | Roles |
|---|---|---|
| `admin` | `admin123` | todos |
| `planner` | `planner123` | planificador, consulta |
| `aprobador` | `aprobador123` | aprobador, consulta |
| `consulta` | `consulta123` | consulta |

OpenAPI: http://localhost:8090/api/maestro/q/swagger-ui y http://localhost:8090/api/proyecciones/q/swagger-ui
(usa un token de Keycloak). Métricas Prometheus en `/q/metrics`, salud en `/q/health`.

## Recorrido

1. **Maestro → Carga masiva** (usuario `admin`): sube `samples/maestro_uva_2627.xlsx` y `samples/maestro_arandano_2627.xlsx`.
   Crea campañas, fundos, sectores, 212 lotes, variedades y alias. En segundos llegan a proyecciones por Kafka.
2. **Cargar proyección** (usuario `planner`): campaña *Uva 2026-27*, formato *GOA · cajas de exportación*,
   el Excel GOA, hoja `BD` como *Presupuesto*. Repite con `FC SEP` y `FC OCT` como *Forecast*.
   Para arándano usa el formato *Piscu · kg brutos* con la hoja `kgs Brutos`.
3. **Revisión**: filas OK, con advertencia o con error, eventos de poda y cosecha (importados o calculados).
   Confirma para pasar el escenario a VALIDADO.
4. **Simulador**: curva semanal con área sombreada, hasta 3 comparaciones, filtros estándar
   (fundo, sector/equipo, variedad, año productivo), etapa (kg campo, proceso o exportable) y unidad (kg o cajas).
   Mueve la cosecha, ajusta el volumen o arrastra un punto. Cada ajuste queda en `tt_aju_ajuste_curva`.
5. **Publicar** (usuario `aprobador`) y **Exportar Excel estándar** (reimportable con la plantilla `ESTANDAR_V1`).
6. **Análisis de sensibilidad** (botón en el simulador): matriz de cambio de fechas (±7 a ±28 días) por cambio de volumen
   (±10 a ±30%) sobre el filtro activo. Métricas: volumen hasta una fecha de corte, pico semanal (capacidad), semana pico o total.
   Clic en una celda para ver su curva frente a la actual y a los extremos de fecha; **Aplicar a la curva** la registra como
   ajustes (desplazamiento + volumen) con el comentario "Desde análisis de sensibilidad".

## Navegación

Menú lateral (en celular se abre con el botón *Menú*):
- **Proyecciones**: Agrícolas (escenarios, cargar proyección), Mano de obra (proyecciones, cargar proyección), Ventas (próximamente).
- **Maestros**: Agrícola (`/maestros/agricola`), Mano de obra (`/maestros/mano-obra`: labores, áreas, historial), Ventas (próximamente).

Las rutas anteriores (`/maestro`, `/escenarios`, `/cargar`) redirigen a las nuevas.

## Proyecciones de mano de obra

Cantidad semanal en **jornales** (o personas) por labor y lote. Las labores de áreas que no usan lote (Packing) van por labor
y, si se quiere, por fundo. Fundos, lotes y campañas vienen del maestro agrícola por Kafka (réplica en `sch_replica`).

1. **Cargar proyección** (rol planner): elige la campaña y descarga la plantilla. Trae las columnas `area, labor_codigo, labor,
   fundo, sector, lote, unidad`, una columna por lunes de la campaña y `total` al final. Incluye una fila por labor de campo y lote
   y una fila por labor de packing.
2. Al subir el Excel se valida sin guardar nada: labor (por código o nombre), lote de la campaña (también por códigos anteriores),
   unidad única (`JORNALES` o `PERSONAS`), cantidades no negativas y semanas fuera de la campaña. Muestra las barras por labor
   y la lista de errores por fila. Con errores no se puede guardar.
3. **Guardar** crea la versión en BORRADOR (`FC 2026-11 v1`, la versión sube con el mismo corte). Un aprobador la **publica**;
   publicar archiva la publicada anterior de la misma campaña y tipo.
4. **Detalle**: barras apiladas por labor y semana, filtro por área y fundo, totales por labor (pico semanal) y por fundo.
   **Descargar Excel** devuelve el mismo formato de la plantilla, listo para corregir y volver a cargar.

Ejemplo con datos aleatorios: `samples/mano_obra_uva_2627_ejemplo.xlsx` (campaña Uva 2627).
Tablas: `sch_proyeccion.tt_pmo_proyeccion_mano_obra` (cabecera) y `tt_dmo_detalle_mano_obra` (labor × lote × semana).
Cargas y cambios de estado quedan en la bitácora del módulo.

## Factores externos y asistente de IA

En el simulador de cada escenario, debajo de la curva, está la sección **Factores externos**. Un factor ajusta la curva por lote, después de los ajustes manuales, y su efecto se pondera por la probabilidad (valor esperado; 100 % = escenario de estrés).

| Tipo | Efecto |
|---|---|
| Clima (ola de calor, lluvias, frío o nubosidad, baja acumulación de frío) | días de adelanto o retraso + % de volumen en la ventana |
| El Niño / La Niña costero (débil a extraordinario) | días + % de volumen |
| Huelga o paro, bloqueo de vías | % de cosecha que no se hace entre dos fechas; una parte se recupera en las semanas siguientes y el resto se pierde |
| Cambio de poda o cianamida por lote | nueva fecha o días por lote; mueve la curva de cada lote |
| Plagas y enfermedades, restricción cuarentenaria | % de volumen |
| Escasez de cosechadores, cierre de puertos | como la huelga |
| Restricción de riego | % de volumen |
| Otro | valores libres |

- Cada tipo trae **valores de referencia por cultivo e intensidad** (`Factores.catalogo()` en proyecciones-service). Son de partida: hay que calibrarlos con agronomía. En cada factor se pueden cambiar.
- Los factores se pueden activar o desactivar sin borrarlos. El formulario muestra una vista previa del efecto antes de guardar. La curva muestra la línea "Sin factores externos" como referencia.
- Solo se editan en escenarios VALIDADO y solo los planners. Al publicar, la curva publicada ya incluye los factores.
- Tablas: `sch_escenario.tt_fes_factor_escenario` y `sch_escenario.ta_sia_sugerencia_ia` (migración V1_011).

**Asistente de IA (Claude, Anthropic).** El planner describe lo que sabe, o deja el cuadro vacío, y el asistente propone factores con valores, probabilidad, justificación, fuente y confianza. Cada propuesta llega con su impacto ya simulado. El planner agrega, ajusta o descarta cada una; nada se aplica solo.

- Opcionalmente busca información actual en la web (ENFEN, SENAMHI, paros, puertos).
- Se envía a Anthropic el resumen del escenario (fundos, lotes, variedades, fechas de poda, curva semanal, factores). No se envían datos de personas.
- Cada consulta queda registrada con usuario, modelo y tokens.

Configuración (en `.env`; sin clave, el resto de la app funciona igual y el asistente aparece como no configurado):

```
ANTHROPIC_API_KEY=...            # obligatorio para activar el asistente (en QA/Prod desde Vault)
IA_MODELO=claude-haiku-5-5       # opcional: modelo por defecto (económico)
IA_MODELO_AVANZADO=claude-opus-5-5  # opcional: al que se escala con «Pedir a Opus»
IA_BUSQUEDA_WEB=true             # false para no permitir búsqueda web
ANTHROPIC_BASE_URL=              # opcional: gateway corporativo delante de la API (debe reenviar el header Authorization)
```

Después: `docker compose up -d proyecciones-service`.

## Edición del maestro y bitácora

Con el rol *Admin maestro* (usuario `admin`) se edita todo el maestro desde **Maestro**: todos los campos menos el id.
Las acciones (Editar, Historial, Eliminar) son botones a la derecha de cada fila, fijos aunque la tabla tenga scroll; los campos
que apuntan a otro maestro (unidad de negocio, fundo, sector, cultivo, variedad, portainjerto, sistema) se editan con dropdowns.
El código del cultivo (UVA, ARANDANO) no se edita: es la clave de integración con proyecciones, plantillas y factores.

| Sección | Qué se puede hacer |
|---|---|
| Lotes por campaña | Agregar lote; editar fundo, sector, código, área, plantación, activo, variedad, portainjerto, sistema, área productiva, plantas, año y estado; quitar de la campaña |
| Fundos y sectores | Fundo: unidad de negocio, código y nombre. Sector: fundo (mueve sus lotes, misma unidad), código y nombre. Se eliminan sin lotes; GENERAL no se elimina |
| Variedades y alias | Variedad: cultivo (si no tiene lotes), código y nombre. Alias: variedad y texto |
| Catálogos | Cultivos (nombre, unidad comercial, kg, etiqueta del sector); unidades de negocio (código, nombre); portainjertos y sistemas (cultivo, código, nombre) |
| Campañas | Cultivo y unidad (si no tiene lotes), código, nombre, fechas, cerrar y reabrir |

Todas las eliminaciones son lógicas (`_bo_flg_eliminacion`). Cada alta, cambio y baja se registra en
`sch_auditoria.ta_bit_bitacora`, en la misma transacción que el cambio, con:
valor anterior y nuevo de cada campo modificado, usuario de Keycloak, fecha y hora (America/Lima), IP y origen
(pantalla/API o carga masiva). Re-subir una carga masiva sin cambios no genera registros.
Se consulta en **Maestro → Historial de cambios** (filtros por entidad, usuario, fechas y texto) o con el botón
**Historial** de cada lote, fundo, variedad o campaña. API: `GET /api/maestro/bitacora`.

Los cambios de proyecciones tienen su propia trazabilidad: `tt_aju_ajuste_curva` (ajustes del simulador) y
`ta_ees_escenario_estado` (cambios de estado de cada escenario).

## Modelo estandarizado

- Dimensiones comunes: cultivo (que es también la unidad de negocio: UVA, ARA), fundo, sector (etiqueta por cultivo: *Equipo* en arándano), lote, variedad, año productivo, semana (lunes ISO 8601), escenario (tipo + fecha de corte + versión).
- Volumen siempre en **kg** de una etapa canónica (`KG_CAMPO`, `KG_PROCESO`, `KG_EXPORTABLE`); las cajas son una vista (kg ÷ kg por unidad comercial).
- Factores entre etapas en `sch_regla.tm_fco_factor_conversion` (uva: 1.313321 exportable→campo, del Excel GOA; arándano: 0.61 campo→proceso y 0.90 proceso→exportable).
- Eventos: `PODA`, `CIANAMIDA` (uva), `INICIO_COSECHA`, `FIN_COSECHA`.

## Modelo del maestro (v2, 27/11/2026)

- **Cultivo = unidad de negocio** (códigos `UVA`, `ARA`): fundos y campañas cuelgan del cultivo.
- **Códigos cortos**: fundo 2 caracteres (CH Challapampa, ML Milagritos, LL Los Laureles, EA El Arenal, LC Las Casuarinas,
  L1 La Esperanza I, L2 La Esperanza II, PI Piscu); variedad 3 caracteres (SGL, SCE, APX…); lotes de Piscu PI01–PI55.
  Si un lote cambia de código, el anterior queda en `lot_js_codigos_anteriores` y la importación lo sigue reconociendo
  (el Excel de Piscu con L01… importa sin cambios).
- **Lote**: ha totales, centro de costo, sistema de cultivo, plantación, activo y polígono (KMZ/KML/GeoJSON → GeoJSON + área geodésica).
- **Lote en la campaña**: ha productivas (no pueden superar las totales), variedad, portainjerto, plantas, año y estado productivo.
- **Variedad**: código, nombre, color `#RRGGBB` y casa genética (catálogo `tm_cge_casa_genetica`).
- **Fundos y sectores** muestran ha totales y ha productivas de la campaña más reciente del cultivo.
- Migraciones `V1_008` (maestro) y `V1_010` (proyecciones) aplican el modelo sobre los datos existentes sin perderlos.

## Desarrollo

```bash
# migraciones (regenerar desde la especificación)
python3 tools/generar_migraciones.py
# maestros de ejemplo desde los forecasts (requiere openpyxl)
python3 tools/generar_maestros_ejemplo.py
# backend: compilar y pruebas (Java 21 en contenedor)
docker run --rm -v scn-m2:/root/.m2 -v "$PWD/services/proyecciones-service":/src -w /src maven:3.9.9-eclipse-temurin-21 mvn -B package
# frontend con recarga en caliente (usa Traefik en :8090 para /api y /auth)
cd web/scenario-web && npm install && npm run dev
```

## Pendiente para después del MVP

- Almacenamiento de objetos: el MVP guarda los Excel en un volumen (`archivos`) y la base solo los metadatos (Lineamiento BD 2.13). Falta el adaptador S3 cuando Arquitectura defina el producto (no se pudo usar MinIO: la imagen ya no es pública).
- Secretos desde Vault/OpenBao (hoy vienen de `.env`).
- Proteger la bitácora a nivel de base: hoy la cuenta de la aplicación es dueña de su base; en QA/Producción separar la cuenta dueña de objetos (Flyway) de la cuenta de ejecución y otorgar a esta última solo `INSERT, SELECT` sobre `ta_bit_bitacora`.
- APISIX como gateway objetivo, alcance por fundo vía claims del JWT.
- Calendario de semanas configurable por cultivo (hoy ISO 8601 para ambos).
- Factores semanales por variedad o equipo (hoy un factor por cultivo).
- Reglas fenológicas (poda → cosecha por variedad) y curvas de cosecha para proyectar solo con fechas.
- Separar el worker de importación (hoy la importación es síncrona: los Excel actuales se procesan en segundos).
- Data Lake (`dim_`/`fact_`) alimentado por `proyecciones.escenario.publicado.v1`, y pipeline GitLab CI.
