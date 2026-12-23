# VernuDesk — Cierre del Sprint 3

> **Sprint:** 3 — Base de conocimientos por organización
> **Estado:** COMPLETADO (2026-12-23) — las siete historias completadas y los cinco criterios de aceptación con evidencia en pruebas; la indexación con una clave real de Gemini queda sin comprobar y pasa al Sprint 4
> **Ubicación:** `docs/SPRINT_3_CIERRE.md` (antes `CURRENT_SPRINT.md`); el sprint operativo continúa en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md)
> **Última actualización:** 2026-12-23
> **Sprint anterior:** [Cierre del Sprint 2](SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](VERNUDESK_SPRINTS.md#sprint-3--base-de-conocimientos-por-organización) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** artículos y PDF gestionados por organización y visibilidad, e indexados para la recuperación vectorial del Sprint 4.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Alcance de conocimiento (VD-015, confirmado por VD-039):** entidades `KnowledgeDocument` y `DocumentChunk`; visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL`; los fragmentos conservan la organización y su documento de origen. PostgreSQL con **pgvector** para los embeddings.
- **Fuera de este sprint (VD-039):** visibilidad `TEAM_RESTRICTED`, versiones, traducciones y colecciones del diseño de datos v1.0. Cada una necesitaría una aprobación expresa.
- **Permisos (matriz v1, ADR-0006):** `knowledge:manage` (propietario y administrador) crea, edita, publica y borra; `knowledge:read_internal` (personal) y `knowledge:read_shared` (todos, también clientes) para leer. Toda operación empieza con `OrganizationAccess.require(…)`.
- Tablas en un esquema `knowledge`, con `organization_id`, RLS (`ENABLE` y `FORCE`) y UUID v7 (VD-025 a VD-027).
- El módulo `knowledge` depende de `organizations` y, desde VD-S3-02, de `storage` (`ObjectStorage`, ADR-0009).
- **Gestión de documentos (VD-045):** PDF de hasta 20 MB; borrado definitivo con fragmentos y archivo; reemplazo del archivo conservando el documento.
- **Fragmentos (VD-048):** un cambio de título, texto o archivo borra los fragmentos en la misma transacción; despublicar o hacer interno los conserva, y la búsqueda solo devuelve los de documentos publicados y visibles para quien busca.
- **Procesamiento asíncrono (VD-028):** la extracción y la indexación son trabajos persistentes, con reintentos e idempotencia, dentro del monolito; sin *brokers* ni servicios nuevos.
- PDF y artículos son entrada no confiable: tipo por contenido, tamaño, número de páginas y fallos controlados (AGENTS.md §8).
- **Interfaz (VD-044):** componentes propios con Angular Aria, CDK y Tailwind sobre los tokens; cada vista nueva con `ui-ux-pro-max`, animaciones de Emil Kowalski y auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir.

## 2. Backlog del Sprint 3

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S3-01` | P0 | BD, BE | `KnowledgeDocument` y `DocumentChunk` con organización, fuente, estado de indexación y visibilidad | Sprint 2 ✔ (los vectores pasan a VD-S3-05) | Completado |
| `VD-S3-02` | P0 | BE | CRUD mínimo de artículos y carga de PDF para quien tiene `knowledge:manage` | VD-S3-01 | Completado |
| `VD-S3-03` | P0 | BE | Visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL` en lecturas y listados | VD-S3-02 | Completado |
| `VD-S3-04` | P0 | BE | Extracción de texto de PDF con controles de tipo, tamaño, páginas y fallos | VD-S3-02; ADR-0010 ✔ | Completado |
| `VD-S3-05` | P0 | BD, BE, INFRA | Fragmentación e indexación en pgvector con metadatos de organización y visibilidad | VD-S3-04; P-2 ✔; P-15 ✔ (ADR-0011) | Completado (falta probarlo con una clave real de Gemini) |
| `VD-S3-06` | P0 | BE | Reindexar o reemplazar al modificar; ningún fragmento consultable de un documento borrado, despublicado o modificado (VD-048) | VD-S3-05 | Completado |
| `VD-S3-07` | P1 | FE | Biblioteca en Angular con el estado de indexación | VD-S3-02 a VD-S3-04 | Completado (disposición Page, [`docs/design/knowledge/direction-approved.md`](design/knowledge/direction-approved.md)) |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-2 — proveedor de LLM y embeddings (servicio, modelo, dimensión, presupuesto, datos) | VD-S3-05 (VD-S3-01 se cerró sin columna vectorial) | **Resuelto** (VD-047, [ADR-0011](adr/0011-embeddings-modelos-de-ia-y-pgvector.md)): IA solo gratuita; embeddings con Gemini `gemini-embedding-001` (768) y chat Gemini Flash en el Sprint 4; solo datos de demostración |
| P-15 — versión definitiva de PostgreSQL y pgvector | Imagen de Compose y Testcontainers (hoy `postgres:17.12` sin pgvector) | **Resuelto** (VD-047): PostgreSQL 17 con pgvector 0.8.7 (`pgvector/pgvector:0.8.7-pg17-bookworm`); se recrea el volumen local (autorizado) |
| Dependencia `knowledge` → `storage` | VD-S3-02 (PDF) | **Resuelto** (VD-045): declarada en `package-info.java` y en P-14 |
| [ADR-0010](adr/0010-indexacion-asincrona-de-documentos.md) — cola de indexación, contexto RLS de los trabajos en segundo plano, PDFBox y límites | VD-S3-04 a VD-S3-06 | **Resuelto**: aceptado el 2026-12-22 (VD-046) e implementado en VD-S3-04 |
| P-16 — auditoría | Acciones sobre documentos | Abierto; sin módulo `audit` |

## 4. Criterios de aceptación del sprint

- [x] Un cliente solo consulta artículos y PDF compartidos de su organización. *API de lectura (VD-S3-03); la recuperación del asistente se comprobará en el Sprint 4.*
- [x] Los fragmentos de A no aparecen en búsquedas autorizadas para B. *VD-S3-06: `ChunkSearch` filtra por la organización autorizada (además de RLS); el asistente del Sprint 4 lo usará.*
- [x] Un documento actualizado o retirado no conserva fragmentos consultables obsoletos. *VD-S3-06 (VD-048).*
- [x] Un PDF inválido o demasiado grande produce un error controlado sin comprometer el proceso. *VD-S3-02 (subida: firma y 20 MB) y VD-S3-04 (análisis: mal formado, cifrado, sin texto, páginas, texto y tiempo).*
- [x] Cada resultado vectorial conserva la referencia al documento y al fragmento de origen. *VD-S3-05: cada vector es de un fragmento (clave primaria y clave foránea compuesta, borrado en cascada) y el fragmento, de su documento; la recuperación que los devuelve llega en el Sprint 4.*

**Demo:** cargar artículos y PDF en dos organizaciones, indexar y mostrar la recuperación filtrada.
**Riesgo a vigilar:** coste de embeddings, documentos hostiles y fragmentos desactualizados.

## 5. Definition of Done

- [x] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo. *(Backend: 329 pruebas; frontend: 227 pruebas en 26 archivos; evidencias por historia en esta página. La llamada real a Gemini no se ejecutó: ver el cierre.)*
- [x] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos). *(`KnowledgeApiIntegrationTests`, `KnowledgeVisibilityIntegrationTests`, `KnowledgeChunkLifecycleIntegrationTests`, `DocumentIndexerIntegrationTests`, `KnowledgeReadRuleTests` y `KnowledgeDocumentTests`; otra organización, el personal y el cliente en cada operación.)*
- [x] Migraciones Flyway versionadas (desde `V8`), probadas desde BD vacía; RLS probado con el rol de aplicación. *(`V8`, `V9` y `V10`; `KnowledgeSchemaIntegrationTests`, `KnowledgePersistenceIntegrationTests` y `PostgreSqlIntegrationTests`; la cola `indexing_jobs` sin RLS por ADR-0010.)*
- [x] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro. *(Siete módulos; `knowledge` depende de las API públicas de `organizations` y `storage`, y ningún controlador depende de `BackgroundOrganizationContext` ni de `ChunkSearch`.)*
- [x] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real. *(Última ejecución el 2026-12-23, VD-S3-07.)*
- [x] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio. *(OpenAPI en los controladores; ADR-0010 y ADR-0011; VD-045 a VD-048; `GEMINI_API_KEY` vacía en `.env.example`.)*

## 6. Evidencias de VD-S3-01

**Migración `V8__knowledge.sql`:** esquema `knowledge` con `USAGE` y permisos por defecto para el rol de aplicación, y dos tablas con RLS (`ENABLE` y `FORCE`) y política por `organization_id`:

- `knowledge.knowledge_documents`: tipo `ARTICLE` o `PDF`; título (≤ 200); un artículo lleva texto (≤ 100 000 caracteres) y ningún archivo, y un PDF lleva la referencia completa al archivo (`storage_key`, nombre original, `application/pdf`, tamaño > 0, SHA-256 de 32 bytes) y ningún texto (`ck_knowledge_documents_source`). La clave de almacenamiento sigue la regla de los adjuntos (ADR-0009): prefijo de la organización y UUID v7, única. Visibilidad `INTERNAL` (por defecto) o `SHARED_WITH_CUSTOMERS`; publicación `DRAFT` (por defecto) o `PUBLISHED`; indexación `PENDING` (por defecto), `PROCESSING`, `INDEXED` o `FAILED`, con motivo solo y siempre en `FAILED` y fecha solo y siempre en `INDEXED`. Creador por FK compuesta a la membresía de la misma organización. Índices para la biblioteca y para lo publicado por visibilidad.
- `knowledge.knowledge_chunks`: organización, documento por FK compuesta `(organization_id, document_id)` con `ON DELETE CASCADE`, posición única por documento, texto (≤ 20 000) y página opcional. No copia visibilidad ni publicación: se leen del documento al recuperar, así que cambiarlas nunca exige reindexar.
- **Sin columna vectorial:** los embeddings irán en su propia tabla con VD-S3-05, cuando estén decididos P-2 y P-15.

**Dominio (`knowledge.internal`):** entidades `KnowledgeDocument` y `DocumentChunk`, sus repositorios, los enumerados `DocumentType`, `DocumentVisibility`, `PublicationStatus` e `IndexingStatus`, y `StoredPdf` (referencia a un PDF ya guardado). Un documento nace borrador interno pendiente de indexar. Cambiar el título, el texto o el archivo lo devuelve a `PENDING`; un proceso de indexación iniciado antes ya no puede terminar ni añadir fragmentos, porque solo se permiten en `PROCESSING`. Visibilidad y publicación no tocan la indexación. El motivo de un fallo es obligatorio y se recorta a 500 caracteres. Sin API HTTP todavía (VD-S3-02); `knowledge` sigue dependiendo solo de `organizations`.

**Diferencias con [`docs/database/modules/KNOWLEDGE.md`](database/modules/KNOWLEDGE.md), por VD-015 y VD-039:** visibilidad `SHARED_WITH_CUSTOMERS` (no `CUSTOMER_SHARED`) y sin `TEAM_RESTRICTED`; sin versiones, traducciones, colecciones, categorías, etiquetas ni contenido JSONB (el texto o el archivo van en el propio documento); publicación sin `ARCHIVED`; vectores aplazados a una tabla propia.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 243 pruebas, 0 fallos (29 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Ciclo de vida (unitarias) | `KnowledgeDocumentTests` (9) | PASÓ | Valores iniciales; artículo frente a PDF; solo publicado y compartido llega a clientes; `PENDING → PROCESSING → INDEXED/FAILED` y reintento limpio; pasos fuera de orden rechazados; un cambio de contenido invalida el proceso en curso; visibilidad y publicación no reindexan; motivo obligatorio y recortado; `StoredPdf` validado |
| Esquema desde BD vacía | `KnowledgeSchemaIntegrationTests` (14), con el rol de aplicación | PASÓ | Valores por defecto y UUID v7; todos los `CHECK` (fuente de artículo y PDF, prefijo y forma de la clave, unicidad, estados, motivo y fecha de indexación, fragmentos); FK compuestas del creador y del fragmento hacia otra organización rechazadas; borrar el documento borra sus fragmentos con `FORCE ROW LEVEL SECURITY` |
| RLS | Mismas pruebas | PASÓ | Otra organización y ausencia de contexto no ven documentos ni fragmentos; desde otro contexto, insertar falla por RLS y actualizar o borrar afecta 0 filas; no se puede mover un documento a otra organización; el contexto no sobrevive a su transacción |
| JPA bajo RLS | `KnowledgePersistenceIntegrationTests` (6) | PASÓ | Artículo y PDF guardados y leídos (con el SHA-256); proceso de indexación con fragmentos ordenados y resultado; fallo con motivo; borrado en cascada; los repositorios de otra organización no ven ni borran nada aunque pidan el id ajeno |
| Migraciones y roles | `PostgreSqlIntegrationTests` | PASÓ | Versiones 1 a 8 instaladas por el dueño; esquema y tablas `knowledge` del dueño, sin `TRUNCATE`; RLS forzado en las tablas de `knowledge`; el rol de aplicación no crea objetos en `knowledge` |

**Riesgo para VD-S3-04 y VD-S3-05:** un proceso de indexación que recorra documentos de todas las organizaciones choca con RLS. Tendrá que trabajar organización por organización con el contexto fijado por `organizations`, o justificar otra vía con un ADR nuevo; `BYPASSRLS` no es una opción.

## 7. Evidencias de VD-S3-02

**Decisiones aplicadas (VD-045, confirmadas el 2026-12-22):** PDF de hasta 20 MB; borrado definitivo con fragmentos y archivo; reemplazo del archivo conservando el documento.

**API (`knowledge.internal`, todo con `knowledge:manage`, es decir, propietario y administrador):**
- `POST /api/organizations/{organizationId}/knowledge/articles` con `{title, body, visibility?}` → `201`.
- `POST …/knowledge/pdfs` (multipart: `file`, y `title` y `visibility` opcionales) → `201`. Sin título, se usa el nombre del archivo sin la extensión.
- `GET …/knowledge/documents`: la biblioteca entera, borradores incluidos, ordenada por última modificación y sin textos. Sin paginar por ahora.
- `GET …/knowledge/documents/{documentId}` (el artículo incluye su texto).
- `PUT …/knowledge/documents/{documentId}` con `{title, body, visibility, publicationStatus}`: un PDF no lleva `body`.
- `PUT …/knowledge/documents/{documentId}/file` (multipart `file`): reemplaza el archivo de un PDF; para un artículo responde `409`.
- `GET …/knowledge/documents/{documentId}/file`: descarga con las mismas cabeceras que los adjuntos (`attachment`, `nosniff`, `private, no-store`).
- `DELETE …/knowledge/documents/{documentId}` → `204`.

**Reglas:**
- Títulos de 1 a 200 caracteres y textos de 1 a 100 000, recortados. Visibilidad `INTERNAL` por defecto.
- Un PDF necesita nombre `.pdf` y la firma `%PDF-` al principio del contenido; nunca se fía del tipo que manda el navegador. Su nombre se sanea con `storage.FileNames`, que ahora comparten los adjuntos.
- Solo un título, un texto o un archivo nuevos devuelven el documento a `PENDING`. Visibilidad y publicación no reindexan, y mandar los valores actuales no escribe nada.
- Cada cambio bloquea la fila del documento (`SELECT … FOR UPDATE`).
- El archivo nuevo se borra si la transacción se deshace. El anterior, o el de un documento borrado, se borra solo al confirmar (`ObjectStorage.delete`, ADR-0009 actualizado).
- La respuesta nunca incluye la clave de almacenamiento ni el SHA-256. Otra organización recibe el mismo `404` que un documento inexistente.

**Pendiente:** lectura para agentes y clientes según visibilidad y publicación (VD-S3-03). Validación profunda del PDF (análisis, páginas) en VD-S3-04. Auditoría (P-16).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 262 pruebas, 0 fallos (19 nuevas); incluye `ApplicationModulesTests` con `knowledge → storage` y los adjuntos de tickets con el límite global a 20 MB |
| API | `KnowledgeApiIntegrationTests` (13) | PASÓ | Artículo como borrador interno y con visibilidad compartida (administrador y propietario); listado sin textos; validación de título, texto y visibilidad; PDF subido, descargado con sus cabeceras y SHA-256 guardado; título por defecto |
| Archivos rechazados | Mismas pruebas | PASÓ | HTML con nombre `.pdf`, PDF con nombre `.txt`, vacío, nombre `../`, sin archivo → `400`; > 20 MB → `413`; ninguno deja fila ni archivo |
| Cambios e indexación | Mismas pruebas | PASÓ | Visibilidad y publicación conservan `INDEXED`; título y texto nuevos → `PENDING`; mismos valores sin escritura (`updated_at` igual); texto para un PDF → `400` |
| Reemplazo y borrado | Mismas pruebas | PASÓ | El reemplazo conserva id, título, visibilidad y publicación, sirve el nuevo contenido y borra el archivo anterior; uno rechazado conserva el actual; borrar quita fila, fragmentos y archivo, y repetir → `404` |
| Autorización | Mismas pruebas | PASÓ | `AGENT` y `CUSTOMER` → `403` en las ocho operaciones, sin cambios; el propietario de otra organización → `404` por la ruta ajena y `404` de documento por la propia, sin cambios ni archivos; sin sesión → `401`; sin CSRF → `403` |
| PDF (unitarias) | `PdfUploadTests` (4) | PASÓ | Firma por contenido, extensión, nombre con RLO, vacío, > 20 MB → `413`; título desde el nombre |
| Almacenamiento | `FileSystemObjectStorageTests` (7) | PASÓ | `delete` en transacción: nada antes del resultado, conserva el archivo si se deshace y lo borra al confirmar; fuera de transacción borra en el acto e ignora el inexistente; claves inválidas rechazadas |

## 8. Evidencias de VD-S3-03

**Regla de lectura** (ADR-0006 y VD-015, en `KnowledgeDocuments.canRead` y en las consultas del listado):

| Permiso (rol) | Lee |
|---|---|
| `knowledge:manage` (propietario, administrador) | Toda la biblioteca, también los borradores, con los datos de gestión |
| `knowledge:read_internal` (agente) | Documentos publicados, internos y compartidos |
| `knowledge:read_shared` (todos; el cliente solo tiene este) | Documentos publicados y compartidos con clientes |

- Las tres lecturas (`GET …/knowledge/documents`, `…/{documentId}` y `…/{documentId}/file`) usan la misma regla. Un documento que el miembro no puede leer responde el mismo `404` que uno inexistente, así que su id no revela nada.
- El listado filtra en la base de datos (publicación y visibilidad en la consulta, que usa el índice parcial `ix_knowledge_documents_readable`), nunca después de cargar.
- **Criterios aplicados por el agente (reversibles):** los borradores solo los ve quien gestiona, también para los agentes, porque un borrador todavía no es contenido. Sin `knowledge:manage`, la respuesta no incluye el estado ni el error de indexación ni el creador (`null`).
- Despublicar un documento o hacerlo interno lo oculta en la petición siguiente; no hay copias que invalidar.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 269 pruebas, 0 fallos (7 nuevas) |
| Regla (unitaria) | `KnowledgeReadRuleTests` | PASÓ | Cuatro roles y un miembro sin permisos frente a borrador o publicado, interno o compartido |
| Lectura por rol | `KnowledgeVisibilityIntegrationTests` (6) | PASÓ | Administrador: los 6 documentos con datos de gestión. Agente: los 4 publicados, sin datos de gestión, con descarga del PDF interno y borradores → `404`. Cliente: solo los 2 publicados y compartidos, con descarga; internos y borradores → `404`, también la descarga |
| Cambios de visibilidad | Mismas pruebas | PASÓ | Hacer interno un documento lo oculta al cliente y no al agente; despublicarlo, a los dos |
| Otra organización | Mismas pruebas | PASÓ | Cliente y propietario de otra organización → `404` por la ruta ajena y `404` de documento por la propia; sus listados no contienen documentos ajenos; sin sesión → `401` |
| Gestión | `KnowledgeApiIntegrationTests` | PASÓ | Agente y cliente siguen con `403` en las cinco operaciones de cambio; un borrador no les aparece en el listado y su lectura y descarga → `404` |

## 9. Evidencias de VD-S3-04

**Decisión aplicada:** [ADR-0010](adr/0010-indexacion-asincrona-de-documentos.md) (VD-046), aceptado el 2026-12-22 con todas las opciones recomendadas.

**Migración `V9__knowledge_indexing_jobs.sql`:**
- `knowledge_documents.indexing_generation`, que sube con cada cambio de título, texto o archivo.
- `knowledge.indexing_jobs`: una fila por documento, con clave foránea compuesta al documento y borrado en cascada. Es la única tabla empresarial **sin RLS** y solo guarda identificadores y planificación; el motivo de un fallo va en el documento, bajo RLS.

**Implementación (`knowledge.internal`):**
- `IndexingQueue`: encolar en la misma transacción que el cambio (*outbox*) y reiniciar el trabajo si ya existía; reclamar con `FOR UPDATE SKIP LOCKED` y una reserva de 10 minutos; reintentar más tarde; completar. Todo filtrado por generación.
- `DocumentIndexer`, en tres pasos:
  1. transacción corta con el contexto de la organización: el documento pasa a `PROCESSING`;
  2. fuera de transacción: lectura del archivo y extracción;
  3. transacción corta: reemplaza los fragmentos y marca `INDEXED`, solo si sigue con la misma generación.
- **Fallos:** los del contenido (`IndexingFailure`) son permanentes. Los demás se reintentan tras 1, 5 y 30 minutos, y tras el cuarto intento el documento pasa a `FAILED`.
- `PdfTextExtractor`: PDFBox 3.0.8 con caché en archivo temporal, página a página. Límites de 300 páginas, 1.000.000 de caracteres y 60 segundos. Rechaza los PDF cifrados (también sin contraseña de usuario) y los que no tienen texto; los mal formados fallan con un motivo fijo.
- `TextChunker`: normaliza el texto no confiable y lo divide en fragmentos de unos 1.200 caracteres con 200 de solapamiento, cortados en párrafo o espacio y sin cruzar de página.
- `IndexingScheduler`: `@Scheduled` cada 5 segundos, activable con `KNOWLEDGE_INDEXING_ENABLED`.
- **Encolado y reindexación:** crear, subir, cambiar el título o el texto y reemplazar el archivo encolan la generación nueva. `POST …/documents/{documentId}/indexing` (`knowledge:manage`, `202`) pide la reindexación.
- **`organizations.BackgroundOrganizationContext`:** fija el contexto solo para una organización existente y activa, y exige transacción. Una prueba ArchUnit impide que lo use un controlador.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 301 pruebas, 0 fallos (32 nuevas); incluye `ApplicationModulesTests` (también la regla ArchUnit) y `DemoSeedIntegrationTests` |
| Indexador | `DocumentIndexerIntegrationTests` (11) | PASÓ | Artículo y PDF (fragmentos por página); reindexación que reemplaza los fragmentos; cada trabajo escribe solo en su organización; PDF cifrado → `FAILED` sin reintento; archivo ilegible → reintentos a 1, 5 y 30 min y `FAILED` tras el cuarto; un cambio durante la extracción descarta el resultado antiguo aunque ya haya empezado otro proceso; reserva vencida que se reclama; intentos agotados; `SKIP LOCKED` sin esperas; organización suspendida → trabajo descartado |
| Extracción (unitarias) | `PdfTextExtractorTests` (5) con PDF reales generados por PDFBox | PASÓ | Texto por página; mal formado y vacío; cifrado con y sin contraseña de usuario; sin texto; más de 300 páginas, exceso de texto y tiempo agotado |
| Fragmentación (unitarias) | `TextChunkerTests` (6) | PASÓ | Normalización de caracteres de control y espacios; corte entre palabras con unos 200 caracteres de solapamiento; preferencia por el salto de párrafo; sin cruzar de página; texto sin espacios |
| Generación (unitaria) | `KnowledgeDocumentTests` | PASÓ | Cada cambio de contenido es una generación nueva; visibilidad y publicación no |
| Esquema `V9` | `KnowledgeSchemaIntegrationTests` (+2), `PostgreSqlIntegrationTests` | PASÓ | Columnas exactas de la cola (sin contenido) y sin RLS; FK de otra organización rechazada; un trabajo por documento; cascada; versión 9; la cola es la única excepción de RLS en `knowledge` |
| API | `KnowledgeApiIntegrationTests` (+2) | PASÓ | Crear, subir, cambiar el texto y reemplazar el archivo encolan su generación; la visibilidad y la publicación no; reindexación `202` con `PENDING`, `403` para agente y cliente y `404` desde otra organización |
| Contexto en segundo plano | `BackgroundOrganizationContextIntegrationTests` (3) | PASÓ | Organización activa enlazada solo durante la transacción; inexistente o suspendida → `OrganizationNotFoundException`; sin transacción → `IllegalStateException` |
| Planificador | `IndexingSchedulerIntegrationTests` | PASÓ | Con el planificador activo (cada 0,2 s), un documento encolado llega a `INDEXED` sin intervención; el contexto se cierra al terminar |
| Aplicación real | Backend reiniciado con el perfil `local` (Flyway aplicó V8 y V9 a la base local); con curl, como `admin@demo.vernudesk.test`, se subió un PDF de dos páginas y un artículo | PASÓ | Ambos `INDEXED` en menos de 8 s; en la base: dos fragmentos de PDF con sus páginas 1 y 2 y uno del artículo; cola vacía. El rol dueño no puede leer los fragmentos sin contexto (RLS forzado) |

## 10. Evidencias de VD-S3-05

**Decisión aplicada:** [ADR-0011](adr/0011-embeddings-modelos-de-ia-y-pgvector.md) (VD-047): IA solo gratuita, PostgreSQL 17 con pgvector 0.8.7 y tabla de vectores propia con RLS.

**Infraestructura:**
- Imagen fija `pgvector/pgvector:0.8.7-pg17-bookworm` en `compose.yaml` y en `TestDatabase`.
- `docker/postgres/initdb/20-create-extensions.sh`: el superusuario crea la extensión `vector`, que no es de confianza.

**Migración `V10__knowledge_chunk_embeddings.sql`:**
- Comprueba que existe la extensión y, si falta, falla con un mensaje claro.
- Tabla `knowledge.knowledge_chunk_embeddings`:
  - `vector(768)` y nombre del modelo;
  - clave foránea compuesta hacia el fragmento con borrado en cascada;
  - índice HNSW por coseno;
  - RLS forzado.
- Reindexación única de los documentos ya indexados, con `FORCE` levantado y restaurado dentro de la transacción.

**Implementación (`knowledge.internal`):**
- **`EmbeddingModelConfiguration`:** Gemini `gemini-embedding-001` (Spring AI 2.1.1, solo el modelo, sin *starter*), creado solo si `GEMINI_API_KEY` tiene valor y sin reintentos internos.
- **`ChunkEmbedder`:**
  - lotes de hasta 100;
  - comprueba 768 valores finitos;
  - un 400 es fallo permanente; 429, 401/403, 5xx y red se dejan a los reintentos de la cola.
- **`ChunkEmbeddingStore`:** `JdbcTemplate` con `?::vector`, en la transacción del paso 3.
- **`DocumentIndexer`:**
  - sin modelo no reclama trabajos (aviso único en el registro);
  - calcula los vectores fuera de transacción (paso 2);
  - guarda fragmentos y vectores juntos antes de marcar `INDEXED` (paso 3).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 318 pruebas, 0 fallos (17 nuevas); incluye `ApplicationModulesTests` y la regla ArchUnit nueva (ningún controlador depende de los vectores, de `ChunkEmbedder` ni de Spring AI) |
| Indexador | `DocumentIndexerIntegrationTests` (14, con `FakeEmbeddingModel`) | PASÓ | Un vector por fragmento, con su modelo, 768 dimensiones y el valor del texto de su fragmento. Reindexar reemplaza también los vectores; otra organización no los ve. Un texto rechazado falla sin reintento; una cuota agotada (429) se reintenta sin guardar fragmentos; sin modelo no se reclama nada ni se gasta un intento |
| Lotes y errores (unitarias) | `ChunkEmbedderTests` (7) | PASÓ | 250 textos se envían en lotes de 100, 100 y 50, en orden. Un 400 es permanente; 429, 403 y 503 se relanzan. Se rechazan una dimensión distinta, un `NaN` y un vector de menos; sin modelo no se puede calcular |
| Configuración | `EmbeddingModelConfigurationTests` (2) | PASÓ | Sin clave, o con una en blanco, no hay modelo. Con clave: `gemini-embedding-001`, 768 dimensiones y `RETRIEVAL_DOCUMENT`. No se envía ninguna petición |
| Esquema `V10` | `KnowledgeSchemaIntegrationTests` (+3), `PostgreSqlIntegrationTests` (+1) | PASÓ | `vector(768)` e índice HNSW por coseno. Rechazados: 767 dimensiones, modelo en blanco, vector duplicado y fragmento de otra organización. El borrado en cascada desde el documento elimina los vectores. RLS: sin contexto y desde otra organización no se ven ni se borran, y no se pueden insertar. pgvector 0.8.7 creado por un superusuario sobre PostgreSQL 17; migraciones 1 a 10 |
| Planificador | `IndexingSchedulerIntegrationTests` | PASÓ | Con el modelo falso, un documento encolado llega a `INDEXED` sin intervención |
| Reindexación de `V10` con datos reales | Imagen nueva sobre el volumen anterior, extensión creada como superusuario y backend reiniciado | PASÓ | Flyway aplicó `V10`. El PDF y el artículo indexados en VD-S3-04 volvieron a `PENDING` con la generación 1 y su trabajo; 0 vectores; `FORCE` restaurado en `knowledge_documents` |
| Volumen recreado (autorizado) | `docker compose down -v`, borrado de `backend/data/storage`, `up` | PASÓ | initdb creó los roles y `vector` 0.8.7; Flyway aplicó V1 a V10 desde cero; datos de demostración cargados de nuevo |
| Aplicación real sin clave | Backend con el perfil `local`; con curl, como `admin@demo.vernudesk.test`, se creó un artículo compartido | PASÓ | El backend arranca y avisa una vez de que falta el modelo. El artículo queda `PENDING`, con su trabajo en cola y 0 intentos, sin fragmentos ni vectores. Se dejó así para comprobarlo con la clave |
| Llamada real a Gemini | Backend con `GEMINI_API_KEY` | NO EJECUTADO | No hay clave en `.env`. Hay que crearla en Google AI Studio, en un proyecto sin facturación (guía de arranque), e importarla antes de arrancar el backend |

## 11. Evidencias de VD-S3-06

**Decisión aplicada:** VD-048. Al despublicar, los fragmentos se conservan y la búsqueda filtra. Al cambiar el contenido, los fragmentos se borran en la misma transacción.

**Implementación (`knowledge.internal`):**
- **`KnowledgeDocuments`:**
  - un cambio de título, texto o archivo borra los fragmentos del documento (y, en cascada, sus vectores) en la misma transacción y encola la nueva generación;
  - visibilidad y publicación no tocan los fragmentos;
  - `POST …/indexing` sin cambios los conserva hasta que la nueva ejecución los reemplaza.
- **`DocumentChunkRepository.deleteByOrganizationIdAndDocumentId`:** ahora es un único `DELETE` JPQL, sin cargar los fragmentos; también lo usa el indexador.
- **`ChunkSearch` y `ChunkEmbeddingStore.nearest`:** búsqueda por distancia coseno, interna y sin HTTP.
  - Empieza con `OrganizationAccess.requireAny` sobre los tres permisos de lectura.
  - Filtra en SQL: organización, documento publicado, visibilidad compartida salvo para quien lee internos, y modelo actual.
  - Devuelve documento, título, tipo, fragmento, página, texto y distancia; nunca el vector.
  - Fija `hnsw.iterative_scan = strict_order` para que los filtros no recorten resultados.
- **Regla ArchUnit:** ningún controlador depende de `ChunkSearch`.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 329 pruebas, 0 fallos (11 nuevas) |
| Ciclo de vida de los fragmentos | `KnowledgeChunkLifecycleIntegrationTests` (11) | PASÓ | Editar un artículo, cambiar el título de un PDF o reemplazar su archivo borra fragmentos y vectores en la misma petición, y el texto anterior no se vuelve a encontrar. Si la nueva indexación falla, no queda ningún fragmento antiguo. Reindexar sin cambios conserva los fragmentos hasta reemplazarlos. Un borrador conserva sus fragmentos, pero nadie lo encuentra, tampoco el administrador; al republicarlo se encuentra sin trabajo nuevo ni cambio de generación. Uno interno lo encuentran el personal y no los clientes. Borrar elimina fragmentos y vectores. Un resultado cita documento, página y fragmento, del más cercano al más lejano. Los vectores de otro modelo no se comparan |
| Multiempresa y acceso (negativas) | Mismas pruebas | PASÓ | El mismo texto en Alpha no aparece en las búsquedas de Beta. Buscar en otra organización responde «no encontrada». Un cambio en Alpha no borra nada de Beta, y el administrador de Beta no puede cambiar el documento de Alpha desde Beta (404). Sin cuenta autenticada no se busca. Se rechazan una consulta de dimensión incorrecta y un límite mayor de 20 |
| Las pruebas detectan el fallo | Se quitó temporalmente el borrado de fragmentos de `KnowledgeDocuments` | PASÓ | 3 pruebas fallaron (editar, cambiar el título o el archivo, fallo al reindexar); código restaurado |
| Aplicación real | — | NO EJECUTADO | Sin `GEMINI_API_KEY` no se generan fragmentos en local; el comportamiento queda cubierto por las pruebas de integración con PostgreSQL real |

## 12. Evidencias de VD-S3-07

**Disposición aplicada:** Page, elegida el 2026-12-23 entre tres prototipos clicables ([`docs/design/knowledge/`](design/knowledge/index.html), [disposición aprobada](design/knowledge/direction-approved.md)).

**Implementación (`frontend/src/app/knowledge/`):**
- **`KnowledgeService`:** llamadas tipadas a la API de VD-S3-02 a VD-S3-06 (listar, leer, crear artículo, subir PDF, cambiar, reemplazar el archivo, reindexar, borrar) y dirección de descarga del mismo origen.
- **Rutas** dentro del shell, con carga diferida: `knowledge`, `knowledge/new`, `knowledge/upload` y `knowledge/:documentId`.
- **Navegación:** «Knowledge» para el personal y «Help articles» para los clientes. Las capacidades `manageKnowledge` y `readInternalKnowledge` reflejan la matriz v1; son solo presentación y el backend autoriza cada llamada.
- **Barra superior:** en la biblioteca, quien gestiona ve «Upload PDF» y «New article» en lugar de «New ticket».
- **Biblioteca (`KnowledgePage`):**
  - columnas por rol;
  - para quien gestiona, filtros «All», «Published», «Drafts» y «Needs attention» con recuentos;
  - búsqueda por título en el navegador, sin distinguir mayúsculas ni tildes, con el filtro y la búsqueda en la dirección;
  - estados de carga, vacío (por rol, filtro y búsqueda) y error;
  - fila entera clicable;
  - mientras algo espera o se indexa, la lista se vuelve a pedir cada 4 s, solo para quien ve la indexación.
- **Documento (`KnowledgeDocumentPage`):**
  - el texto en párrafos, o la tarjeta del PDF con «Download»;
  - para quien gestiona, la columna de ajustes: publicación, visibilidad (`vd-select`), indexación con su error, «Try again» o «Index again», datos, y borrado con confirmación en línea que `Esc` cancela;
  - «Edit» o «Rename» en el sitio, con el aviso de que un título, texto o archivo nuevo se vuelve a indexar (VD-048);
  - «Replace file» con comprobación previa en el navegador;
  - consulta cada 4 s mientras se indexa;
  - un documento ajeno o inexistente muestra el mismo mensaje.
- **Formularios:** `NewArticlePage` y `UploadPdfPage`, con:
  - contadores;
  - visibilidad «Internal» por defecto (`VisibilityChoice`, botones de opción nativos);
  - resumen de errores enlazado que recibe el foco;
  - errores del servidor (400, 403 y 413);
  - aviso del navegador antes de salir con cambios;
  - al crear, se abre el documento con un aviso;
  - sin `knowledge:manage`, la página explica que solo pueden añadir documentos los propietarios y administradores.
- **Estilos:** `styles/components/knowledge.css` (capa `components`, sin CSS por componente, VD-044). Iconos nuevos: `file-text`, `upload`, `download`, `globe`, `trash` y `pencil`.
- **Movimiento:**
  - entrada de la página y del contenido que se sustituye (formulario, confirmación) con 180 ms y desplazamiento;
  - el punto de «Indexing» late;
  - todo se desactiva con `prefers-reduced-motion`.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Compilación | `cd frontend && npm run build` | PASÓ | Cada página en su propio fragmento diferido |
| Pruebas Angular | `npm test -- --watch=false` | PASÓ | 227 pruebas, 0 fallos (54 nuevas: 52 de `knowledge`, 1 de navegación y 1 del shell) |
| Las pruebas detectan el fallo | Se cambió `isIndexing` para ignorar `PROCESSING` y el título enviado al publicar | PASÓ | 4 pruebas distintas fallaron; código restaurado |
| Roles y permisos (negativas) | Pruebas de página | PASÓ | Sin `knowledge:manage` no hay ajustes, filtros, autor, borradores ni formularios; el personal no ve publicación ni indexación; el cliente no ve visibilidad; sin consultas periódicas para quien no ve la indexación; un 404 muestra el mismo mensaje para un documento inexistente o ajeno |
| Aplicación real | Guion CDP con Chrome sin interfaz contra `ng serve` y el backend local, con las cuentas de demostración | PASÓ | El propietario crea un artículo compartido y sube un PDF real; ambos aparecen como borradores en espera; los publica, edita, cambia la visibilidad y los borra. El agente solo ve lo publicado, sin ajustes y con «Only owners and administrators add documents» en `knowledge/new`; el cliente ve «Help articles» solo con lo compartido y publicado. La biblioteca queda como estaba y no hay errores de consola. Capturas en escritorio, tablet (900 px), móvil (390 px) y oscuro |
| Auditoría `web-design-guidelines` | Revisión de los archivos de `knowledge/` y del shell | PASÓ | Corregido: `name` en los campos, errores de archivo con el siguiente paso, marcador «Uses the file name…», aviso al salir con la edición sin guardar, contador con formato numérico, `text-balance` en el título, foco visible dentro de los filtros desplazables, columnas de la tabla en tablet y filtro partido en móvil. No corregido: botones con mayúscula inicial (la marca usa mayúscula solo al inicio, como el resto de la aplicación); `focus:outline-none` en los encabezados que reciben el foco por programa (`tabindex="-1"`), igual que en los tickets |
| Indexación real con Gemini | — | NO EJECUTADO | Sin `GEMINI_API_KEY` los documentos se quedan en «Waiting»; la transición a «Indexing» e «Indexed» está cubierta por las pruebas con temporizadores simulados |

## 13. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-22 | Sprint 2 cerrado ([SPRINT_2_CIERRE.md](SPRINT_2_CIERRE.md)). Sprint 3 iniciado con el backlog del plan; P-2 y P-15 señalados como bloqueos de la indexación | Solo documentación | VD-S3-01 |
| 2026-12-22 | VD-S3-01: `V8__knowledge.sql` (esquema `knowledge`, documentos y fragmentos con RLS), entidades y repositorios en `knowledge.internal`; vectores aplazados a VD-S3-05 | `.\mvnw.cmd test`: 243 pruebas, 0 fallos | VD-S3-02 |
| 2026-12-22 | VD-S3-02: API de gestión de la biblioteca (artículos, PDF, cambios, reemplazo, descarga y borrado) con `knowledge:manage`; `ObjectStorage.delete` y `FileNames` en `storage`; VD-045 y actualización de ADR-0009 | `.\mvnw.cmd test`: 262 pruebas, 0 fallos | VD-S3-03 |
| 2026-12-22 | VD-S3-03: listado, lectura y descarga por permiso, visibilidad y publicación; datos de gestión solo para `knowledge:manage` | `.\mvnw.cmd test`: 269 pruebas, 0 fallos | VD-S3-04 |
| 2026-12-22 | Propuesta de [ADR-0010](adr/0010-indexacion-asincrona-de-documentos.md) para VD-S3-04 (sin implementar) | Solo documentación | Respuestas del responsable a ADR-0010 |
| 2026-12-22 | ADR-0010 aceptado (VD-046). VD-S3-04: cola `indexing_jobs` (`V9`), indexador en tres pasos, extracción con PDFBox y límites, fragmentación, reintentos, `BackgroundOrganizationContext` y reindexación a petición | `.\mvnw.cmd test`: 301 pruebas, 0 fallos; PDF y artículo indexados en la aplicación real | Decidir P-2 y P-15 (VD-S3-05) o seguir con VD-S3-07 |
| 2026-12-22 | Propuesta de [ADR-0011](adr/0011-embeddings-modelos-de-ia-y-pgvector.md) para P-2 y P-15: embeddings, modelo de lenguaje, política de datos, presupuesto, tabla de vectores con RLS y PostgreSQL 17 con pgvector 0.8.7 (sin implementar) | Solo documentación | Respuestas del responsable a ADR-0011 |
| 2026-12-22 | ADR-0011 aceptado (VD-047) con la IA toda gratuita: Gemini para embeddings y chat, PostgreSQL 17 con pgvector 0.8.7, tabla de vectores propia con RLS; P-2 y P-15 resueltos | Solo documentación | VD-S3-05 |
| 2026-12-22 | VD-S3-05: pgvector 0.8.7 (imagen fija y extensión en initdb), `V10` (vectores de 768 con RLS, HNSW y reindexación única), `ChunkEmbedder` con Gemini gratuito y lotes de 100, sin modelo la cola espera; volumen local recreado | `.\mvnw.cmd test`: 318 pruebas, 0 fallos; `V10` y arranque sin clave comprobados en la aplicación real; llamada a Gemini NO EJECUTADA (sin clave) | Crear `GEMINI_API_KEY` y comprobar la indexación real; después VD-S3-06 |
| 2026-12-22 | VD-S3-06 (VD-048): un cambio de título, texto o archivo borra los fragmentos y vectores en la misma transacción; despublicar los conserva; búsqueda interna `ChunkSearch` solo con publicados y visibles, sin HTTP; borrado de fragmentos en un único `DELETE` | `.\mvnw.cmd test`: 329 pruebas, 0 fallos (11 nuevas); comprobado que las pruebas fallan sin el borrado; aplicación real NO EJECUTADA (sin clave no hay fragmentos) | Crear `GEMINI_API_KEY` y comprobar la indexación real; VD-S3-07 |
| 2026-12-23 | VD-S3-07: tres prototipos clicables de la biblioteca (Page, Editor y Shelves) sobre la alternativa D, con las reglas del backend y la indexación simulada | Capturas con Chromium sin interfaz (escritorio, cliente en oscuro y móvil); sin errores de consola en 11 estados | Elegir disposición y construirla en Angular |
| 2026-12-23 | Disposición Page elegida. VD-S3-07: biblioteca en Angular (lista con filtros y búsqueda, documento con ajustes, nuevo artículo y subida de PDF), navegación por rol, acciones de la barra superior y consulta periódica mientras se indexa | `npm run build` PASÓ; `npm test -- --watch=false`: 227 pruebas, 0 fallos; recorrido real por los tres roles sin errores de consola; auditoría `web-design-guidelines` corregida | Comprobar la indexación con una clave real y cerrar el Sprint 3 |
| 2026-12-23 | Commit `4dd0ff7` de VD-S3-07. **Cierre del Sprint 3** pedido por el responsable sin la clave de Gemini: Definition of Done repasada, criterios marcados en VERNUDESK_SPRINTS.md y este documento movido a `docs/SPRINT_3_CIERRE.md`; la comprobación con Gemini pasa al Sprint 4 | `cd backend && ./mvnw test`: 329 pruebas, 0 fallos (sin cambios del backend desde VD-S3-06); frontend sin cambios desde la batería de VD-S3-07 (227 pruebas) | Sprint 4 |

## 14. Cierre del Sprint 3 — 2026-12-23

- **Objetivo logrado:** Sí, con una salvedad. Los artículos y PDF se gestionan por organización y visibilidad, se extraen, se fragmentan y quedan listos para la recuperación vectorial, sin acceso entre organizaciones. Los vectores de Gemini no se han calculado nunca fuera de las pruebas: sin `GEMINI_API_KEY`, la cola espera y los documentos se quedan en `PENDING`.
- **Historias terminadas:** las siete: VD-S3-01 a VD-S3-07 (seis P0 y una P1).
- **Demo / evidencia:**
  - Con las cuentas de demostración, el propietario crea un artículo y sube un PDF desde la biblioteca, los publica, los edita, cambia su visibilidad y los borra. El agente solo ve lo publicado y el cliente solo lo publicado y compartido (evidencias de VD-S3-07).
  - Sin clave, la extracción y la fragmentación de un PDF y un artículo se comprobaron en la aplicación real con VD-S3-04.
  - **No se hizo la demo prevista** («indexar y mostrar recuperación filtrada»): no hay vectores reales y `ChunkSearch` no tiene HTTP hasta el Sprint 4. La recuperación filtrada por organización, visibilidad y publicación se demuestra con `KnowledgeChunkLifecycleIntegrationTests` y el modelo determinista `FakeEmbeddingModel`. Los datos de demostración tienen una sola organización.
- **Pruebas ejecutadas:**
  - `cd backend && ./mvnw test`: PASÓ (329 pruebas, 0 fallos; incluye RLS con el rol de aplicación, Spring Modulith, la cola de indexación, pgvector y la carga de datos de demostración).
  - `cd frontend && npm run build`: PASÓ; `npm test -- --watch=false`: PASÓ (227 pruebas en 26 archivos).
  - Indexación con Gemini: NO EJECUTADA (sin clave).
- **ADR y decisiones:**
  - [ADR-0010](adr/0010-indexacion-asincrona-de-documentos.md): indexación asíncrona, VD-046.
  - [ADR-0011](adr/0011-embeddings-modelos-de-ia-y-pgvector.md): IA gratuita con Gemini y pgvector 0.8.7, VD-047; resuelve P-2 y P-15.
  - Decisiones VD-045 (gestión de la biblioteca, 20 MB, borrado definitivo y dependencia `knowledge` → `storage`) y VD-048 (fragmentos al modificar y al despublicar).
- **Defectos y riesgos abiertos:**
  - **Embeddings sin probar contra Gemini.** Falta comprobar la clave, la dimensión de 768 en la respuesta real y los límites del nivel gratuito (peticiones por minuto y por día). Spring AI 2.1.1 no envía el *task type* (nota de ADR-0011).
  - El nivel gratuito de Gemini puede cambiar o cortarse; solo se usan datos de demostración (VD-047).
  - Sin auditoría de las acciones sobre documentos (VD-029; P-16 sigue sin planificar).
  - La búsqueda de la biblioteca filtra por título en el navegador; sirve para el volumen del MVP.
  - Los datos de demostración tienen una sola organización.
  - `docs/VERNUDESK_CONTEXT.md` y `README.md` describen un estado anterior: el README aún dice que los módulos son paquetes vacíos.
- **Trabajo que pasa al siguiente sprint:**
  - Ninguna historia.
  - La comprobación real de los embeddings (crear `GEMINI_API_KEY` e indexar la demo) es la primera acción del Sprint 4, porque el RAG la necesita.
  - Siguen como pendientes transversales P-16 (auditoría) y P-3 (correo).

## 15. Siguiente acción

Sprint 4 en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).
