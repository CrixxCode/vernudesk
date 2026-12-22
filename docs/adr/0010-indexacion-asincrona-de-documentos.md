# ADR-0010: Indexación asíncrona de documentos y extracción de texto de PDF

- **Fecha:** 2026-12-22
- **Estado:** Aceptado (el responsable aprobó el 2026-12-22 todas las opciones recomendadas; VD-046). Se implementa en `VD-S3-04`.
- **Decisiones relacionadas:** VD-015 (`KnowledgeDocument`, `DocumentChunk`), VD-028 (procesamiento asíncrono fiable: persistencia, reintentos, idempotencia, *outbox*), VD-045 (PDF de hasta 20 MB), [ADR-0003](0003-roles-de-base-de-datos-y-rls.md) (sin `BYPASSRLS`), [ADR-0007](0007-aceptacion-de-invitaciones-y-contexto-rls.md) y [ADR-0008](0008-alta-de-organizaciones-por-el-operador.md) (únicas excepciones actuales al contexto RLS), [ADR-0009](0009-almacenamiento-de-adjuntos.md) (archivos en disco).

## Contexto

`VD-S3-04` pide extraer el texto de los PDF con controles de tipo, tamaño, número de páginas y fallos. Es el primer trabajo en segundo plano del proyecto, y obliga a decidir cuatro cosas:

1. **Cómo se guardan y se reintentan los trabajos.** VD-028 exige trabajos persistentes, con reintentos e idempotencia, dentro del monolito y sin *brokers*.
2. **Cómo encuentra el trabajo pendiente un proceso que no pertenece a ninguna organización.** Todas las tablas de `knowledge` tienen RLS forzado y, sin contexto, no devuelven filas. Ni siquiera `organizations.organizations` se puede listar sin contexto. ADR-0003 prohíbe `BYPASSRLS`, y AGENTS.md §6 exige un ADR nuevo para cualquier otra forma de fijar el contexto.
3. **Con qué se lee el PDF y con qué límites.** Un PDF es entrada hostil: puede estar mal formado, cifrado, ser una bomba de descompresión, tener miles de páginas o no tener texto (un escaneo).
4. **Qué parte del proceso entra en `VD-S3-04` y qué parte en `VD-S3-05`,** que añade los embeddings y está bloqueada por P-2 y P-15.

Datos externos comprobados el 2026-12-22:
- Apache PDFBox va por la **3.0.8**, publicada en julio de 2026. Requiere Java 8 o superior y no tiene dependencias de ejecución salvo `commons-logging`.
- Spring Modulith 2.x incluye un **registro de publicación de eventos** (*Event Publication Registry*). Persiste los eventos de los `@ApplicationModuleListener` en una tabla `event_publication`. Desde la 2.0 registra estados (publicado, en proceso, completado, fallido, reenviado) y permite reenviar los fallidos con `FailedEventPublications`. No reintenta solo con esperas crecientes: el reenvío hay que programarlo.

## Opciones

### 1. Mecanismo de trabajos

| Opción | Resumen | A favor | En contra |
|---|---|---|---|
| **A. Tabla de trabajos propia** | `knowledge.indexing_jobs`, una fila por documento, escrita en la misma transacción que el cambio del documento (*outbox*). Un `@Scheduled` reclama trabajos con `SELECT … FOR UPDATE SKIP LOCKED`. | Reintentos, esperas y límites exactos; estado visible en SQL; idempotente por diseño (una fila por documento); sin dependencias nuevas; se aprende el patrón entero. | Más código propio (reclamar, liberar, reintentar); si el Sprint 5 necesita otra cola, habrá que decidir si se generaliza. |
| B. Registro de eventos de Spring Modulith | Al cambiar un documento se publica `DocumentIndexingRequested`; un `@ApplicationModuleListener` lo procesa y Modulith guarda la publicación hasta completarla. | Menos código; patrón *outbox* oficial del framework; sirve también para el resto de módulos. | Los reintentos con espera y el límite de intentos hay que construirlos encima de `FailedEventPublications`. La tabla `event_publication` guarda eventos serializados de todos los módulos, también sin RLS. Es más difícil razonar sobre «un solo trabajo por documento». |
| C. Librería de trabajos (JobRunr, db-scheduler) | Cola y planificador hechos, sobre PostgreSQL. | Reintentos, panel y planificación ya resueltos. | Una dependencia y sus tablas para un único trabajo; AGENTS.md §10 pide no añadir librerías sin necesidad concreta. |

### 2. Contexto RLS del proceso en segundo plano

| Opción | Resumen | A favor | En contra |
|---|---|---|---|
| **A. Cola sin RLS con solo identificadores + contrato de contexto para trabajos** | La tabla de trabajos no tiene RLS y solo guarda identificadores y datos de planificación, sin contenido. El proceso lee de ella la organización y, para cada trabajo, fija el contexto con un contrato nuevo de `organizations`, que antes comprueba que la organización existe y está activa. | Todo el trabajo real (documento, archivo, fragmentos) sigue bajo RLS de una sola organización por transacción. La excepción es pequeña y verificable. | Es una tercera excepción a la regla del contexto. Cualquier código del backend podría llamar al contrato; la restricción es de diseño y de revisión, no técnica. |
| B. Recorrer organizaciones | El proceso lista las organizaciones activas y, para cada una, busca documentos pendientes con su contexto. | La cola puede tener RLS. | Listar organizaciones sin contexto también es una excepción. Cuesta una consulta por organización y por ciclo, aunque no tenga nada pendiente. |
| C. Función `SECURITY DEFINER` o rol con `BYPASSRLS` | Una función o un rol del trabajador se salta RLS. | Simple de consultar. | `FORCE ROW LEVEL SECURITY` también aplica al dueño de la tabla, así que una función `SECURITY DEFINER` no basta. Un rol con `BYPASSRLS` está prohibido (ADR-0003). |

### 3. Lectura del PDF

| Opción | A favor | En contra |
|---|---|---|
| **A. Apache PDFBox 3.0.8 directamente** | Librería de referencia en Java, pequeña, mantenida por Apache. Permite extraer página a página, controlar la memoria (caché en archivo temporal) y detectar el cifrado. | Hay que escribir los controles alrededor (páginas, tiempo, caracteres). |
| B. Apache Tika | Detecta y extrae muchos formatos. | Mucho más grande para un solo formato; por debajo usa PDFBox. |
| C. Lector de PDF de Spring AI | Encaja con la integración de IA prevista. | Spring AI aún no está en el proyecto y su elección va con P-2. También usa PDFBox por debajo, y controla menos los límites. |

## Decisión

**Opción A en los tres puntos**, con estas reglas.

### 1. Trabajos en `knowledge.indexing_jobs` (migración `V9`)

- **Columnas:** `organization_id`, `document_id` (único: un trabajo por documento), `generation`, `attempts`, `available_at`, `locked_until`, `created_at`, `updated_at`. Clave foránea compuesta `(organization_id, document_id)` hacia el documento, con `ON DELETE CASCADE`. **Sin columnas de contenido ni mensajes de error.** El motivo de un fallo se guarda en `knowledge_documents.indexing_error`, que está bajo RLS.
- **Generación:** `knowledge_documents` gana una columna `indexing_generation` que sube con cada `requestIndexing()`. Así, un proceso que empezó antes de un cambio no puede guardar su resultado aunque, entretanto, otro proceso haya pasado el documento de nuevo a `PROCESSING`. Sin este número, ese proceso antiguo terminaría con texto desactualizado.
- **Encolar en la misma transacción** que crea el documento, cambia su título, texto o archivo, o pide reindexarlo: se inserta o se reinicia la fila del trabajo (`attempts = 0`, `available_at = now()`, nueva generación). Si la transacción se deshace, no queda trabajo.
- **Reclamar:** un `@Scheduled` cada 5 segundos selecciona hasta 5 trabajos disponibles (`available_at <= now()` y sin bloqueo vigente) con `FOR UPDATE SKIP LOCKED`, los marca con `locked_until = now() + 10 min` y suma un intento. Es seguro aunque haya varias instancias.
- **Procesar cada trabajo en tres pasos,** sin mantener una transacción abierta mientras se analiza el archivo:
  1. Transacción corta, con el contexto de su organización: pasa el documento a `PROCESSING` y anota la generación y la clave del archivo.
  2. Fuera de transacción: lee el archivo de `ObjectStorage` y extrae el texto con los límites del punto 3.
  3. Transacción corta, con el contexto de su organización: si el documento sigue en `PROCESSING` con la misma generación, reemplaza sus fragmentos, lo marca `INDEXED` y borra el trabajo. Si no, descarta el resultado.
- **Reintentos:** solo para fallos transitorios (no se puede leer el archivo, error de base de datos o el proceso se cae a mitad). Hasta 3 intentos, con esperas de 1, 5 y 30 minutos. Agotados los intentos, el documento queda `FAILED`.
- **Fallos permanentes:** PDF mal formado, cifrado, sin texto, demasiado grande o fuera de tiempo. No se reintentan: el documento pasa a `FAILED` con un motivo fijo, legible y sin contenido del archivo, y el trabajo se borra. Volver a subir el archivo o pedir la reindexación crea un trabajo nuevo.
- **Proceso caído:** si una instancia muere a mitad, el trabajo vuelve a estar disponible cuando vence `locked_until`. El documento que quedó en `PROCESSING` se recupera al reclamarlo de nuevo: el intento ya contó.

### 2. Contexto RLS para trabajos en segundo plano

- `indexing_jobs` **no tiene RLS**. Es la única tabla de `knowledge` sin él, y se justifica porque solo guarda identificadores y fechas. El rol de aplicación tiene `SELECT, INSERT, UPDATE, DELETE`, sin `TRUNCATE`. Una prueba comprueba que la tabla no tiene columnas de contenido.
- **Contrato nuevo en `organizations`:** `BackgroundOrganizationContext.bind(organizationId)`.
  - Exige una transacción activa.
  - Fija el contexto con `OrganizationDatabaseContext`.
  - Después comprueba, ya con el contexto fijado, que la organización existe y está `ACTIVE`; si no lo está, lanza una excepción y el trabajo se descarta.
  - No concede permisos de ningún usuario: no hay usuario.
- **Solo pueden usarlo** los procesos en segundo plano cuyo trabajo venga de una fila escrita por el propio backend bajo el contexto de esa organización, nunca de datos de una petición HTTP. Se documenta en el contrato, en AGENTS.md §6 como tercera excepción y en una prueba de arquitectura que comprueba que ningún `@RestController` depende de él.

### 3. Extracción con Apache PDFBox 3.0.8

- **Carga:** con caché en archivo temporal (`IOUtils.createTempFileOnlyStreamCache()`), para que la memoria no dependa del tamaño ni de la compresión del PDF.
- **Límites** (valores propuestos):
  - hasta **300 páginas**;
  - hasta **1.000.000 de caracteres** de texto extraído;
  - **60 segundos** por documento, comprobados entre página y página.
  - Superar cualquiera de ellos es un fallo permanente.
- **Sin OCR:** un PDF sin capa de texto falla con «The PDF has no text layer.». Los PDF cifrados, también con contraseña vacía, fallan con «The PDF is encrypted.».
- **Texto no confiable:** se normalizan los espacios y se eliminan los caracteres de control. No se interpreta nada del contenido. La defensa contra la inyección de instrucciones en el texto recuperado se diseña con el RAG (Sprint 4).

### 4. Reparto entre `VD-S3-04` y `VD-S3-05`

- **`VD-S3-04`:** cola, procesamiento, extracción y **fragmentación en `knowledge_chunks`**.
  - Los artículos también pasan por la cola, sin extracción.
  - Fragmentos de unos 1.200 caracteres, con 200 de solapamiento, cortados en un espacio o un salto de párrafo.
  - Un fragmento de PDF nunca cruza de página, para que `page_number` sea exacto.
  - `INDEXED` significa entonces que los fragmentos están al día.
- **`VD-S3-05`:** añade los embeddings, tras decidir P-2 y P-15. El paso 3 calculará los vectores antes de marcar `INDEXED`, y los documentos existentes se reindexarán una vez.
- Los documentos se indexan aunque sean borradores, para que publicar no espere a la indexación: la visibilidad se comprueba al leer (VD-S3-03).

## Consecuencias

**Positivas:**
- Cumple VD-028 sin servicios ni librerías de cola.
- Todo el contenido sigue protegido por RLS, una organización por transacción.
- Un cambio de contenido nunca deja fragmentos desactualizados como válidos: lo impide la generación.
- Un PDF hostil falla de forma controlada, sin agotar la memoria ni bloquear la cola.

**Negativas y riesgos aceptados:**
- Tercera excepción al contexto RLS; depende de revisión y de una prueba de arquitectura.
- Una tabla sin RLS, aunque solo con identificadores.
- Una dependencia nueva, PDFBox (y `commons-logging`).
- Un hilo programado dentro del monolito: en una demo con una sola instancia basta, y `SKIP LOCKED` lo deja preparado para más.
- El límite de tiempo se comprueba entre páginas, así que una sola página patológica podría pasarse de los 60 segundos. Si llega a ocurrir, se revisará en el Sprint 6 (endurecimiento), por ejemplo con un proceso aparte.
- Sin auditoría de los fallos de indexación (P-16).

## Validación prevista

- **`V9` desde una base de datos vacía:**
  - clave foránea compuesta del trabajo, que rechaza un documento de otra organización;
  - borrado en cascada;
  - la tabla no tiene columnas de contenido;
  - el rol de aplicación no puede hacer `TRUNCATE`.
- **Cola:**
  - encolar en la misma transacción, sin trabajo si se deshace;
  - un trabajo por documento;
  - `SKIP LOCKED` con dos procesos a la vez;
  - bloqueo vencido que se recupera;
  - reintentos con sus esperas y fallo tras el tercero.
- **Generación:** un cambio de contenido durante la extracción descarta el resultado antiguo, también si otro proceso ya empezó.
- **PDF hostiles:** mal formado, cifrado, sin texto, más de 300 páginas, demasiado texto, tiempo agotado y nombre `.pdf` con otro contenido. Todos acaban en `FAILED` con su motivo y sin reintento.
- **RLS:**
  - el contrato de contexto rechaza una organización inexistente o inactiva;
  - un trabajo de A nunca escribe fragmentos de B;
  - sin contexto no se lee ningún documento.
- **Arquitectura:** ningún controlador depende de `BackgroundOrganizationContext`; `ApplicationModulesTests` pasa.

## Respuestas del responsable (2026-12-22)

«Sí a todo lo recomendado»: tabla de trabajos propia (1.A); tercera excepción de contexto RLS con la cola sin RLS y `BackgroundOrganizationContext` (2.A); Apache PDFBox 3.0.8 (3.A); 300 páginas, 1.000.000 de caracteres y 60 segundos, sin OCR y rechazando los PDF cifrados; 3 reintentos con esperas de 1, 5 y 30 minutos solo para fallos transitorios; la fragmentación entra en `VD-S3-04` y los embeddings quedan para `VD-S3-05`.

## Notas de implementación (22-12-2026, `VD-S3-04`)

No cambian la decisión; explican cómo se aplicó.
- «3 reintentos con esperas de 1, 5 y 30 minutos» se aplica como un primer intento y hasta tres reintentos: el documento pasa a `FAILED` («Indexing failed after 4 attempts.») si falla el cuarto (`DocumentIndexer.MAX_ATTEMPTS`).
- La reindexación a petición es `POST /api/organizations/{id}/knowledge/documents/{documentId}/indexing` (`knowledge:manage`, `202`): nueva generación y trabajo nuevo.
- Una organización inactiva no se procesa: su trabajo se borra y el documento queda `PENDING`; se puede volver a pedir su indexación.
- Las pruebas desactivan el planificador y llaman a `DocumentIndexer.runOnce()`; `IndexingSchedulerIntegrationTests` lo activa en un contexto propio que se cierra al terminar.

## Preguntas que se plantearon

1. **Mecanismo de trabajos:** ¿A (tabla propia, recomendada), B (registro de eventos de Spring Modulith) o C (librería)?
2. **Contexto RLS:** ¿se aprueba la tercera excepción, con una cola sin RLS que solo guarda identificadores y el contrato `BackgroundOrganizationContext`?
3. **Librería:** ¿Apache PDFBox 3.0.8?
4. **Límites:** ¿300 páginas, 1.000.000 de caracteres y 60 segundos, sin OCR y rechazando los PDF cifrados?
5. **Reintentos:** ¿3 intentos con esperas de 1, 5 y 30 minutos, solo para fallos transitorios?
6. **Reparto:** ¿la fragmentación entra en `VD-S3-04` y `VD-S3-05` se queda con los embeddings?
