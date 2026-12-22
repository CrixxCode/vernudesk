# ADR-0011: Proveedor de embeddings y de modelo de lenguaje, y versión de PostgreSQL con pgvector

- **Fecha:** 2026-12-22
- **Estado:** Aceptado el 2026-12-22 (VD-047), con un cambio sobre la propuesta: **todos los modelos de IA serán gratuitos** hasta que el responsable diga lo contrario, también el de chat. Se implementa en `VD-S3-05`; el chat, en el Sprint 4.
- **Decisiones relacionadas:** VD-015 (PostgreSQL con pgvector), VD-016 (RAG con Spring AI dentro del monolito), VD-028 (procesamiento asíncrono fiable), VD-046 y [ADR-0010](0010-indexacion-asincrona-de-documentos.md) (cola de indexación y fragmentos), [ADR-0003](0003-roles-de-base-de-datos-y-rls.md) (roles de base de datos, sin `BYPASSRLS`), P-9 (hosting de la demo, Sprint 6).

## Contexto

`VD-S3-05` añade los embeddings de los fragmentos que ya genera `VD-S3-04`. Para hacerlo hay que cerrar dos pendientes:

- **P-2, proveedor de LLM y embeddings:** servicio, modelo, dimensión del vector, presupuesto, límites y política de datos. La dimensión fija el tipo de la columna vectorial: cambiar de modelo obliga a migrar y a reindexar. El modelo de lenguaje no se usa hasta el Sprint 4 (`VD-S4-01`), pero conviene saber ya con qué proveedor se trabajará.
- **P-15, versión de PostgreSQL y pgvector:** hoy Compose y Testcontainers usan `postgres:17.12-alpine3.23`, sin pgvector.

**Restricción del responsable (2026-12-22):** el proyecto se financia solo, así que el modelo tiene que ser **gratuito o muy barato**. El coste manda en la elección del proveedor, por delante de la comodidad.

Además hay que decidir dónde se guardan los vectores y cómo entran en la indexación en tres pasos de ADR-0010.

### Datos externos comprobados el 2026-12-22

**Spring AI**
- **2.1.0 GA** se publicó el 2026-11-20. Está construido sobre Spring Boot 4.2, la versión del proyecto. Maven Central ya muestra la 2.1.1; hay que confirmarla al implementar.
- Integra embeddings de OpenAI, Azure OpenAI, Mistral, Ollama, Transformers (ONNX, dentro de la JVM), Amazon Bedrock, **Google GenAI** (clave de la API de Gemini o Vertex AI), OCI y PostgresML. **Voyage no tiene integración propia.**
- El chat con Claude va en `spring-ai-starter-model-anthropic`, que en la 2.1 usa el SDK oficial de Anthropic para Java (3.x). El chat con Gemini también está integrado.

**Embeddings**

| Proveedor y modelo | Precio | Dimensiones | Condiciones |
|---|---|---|---|
| **Google Gemini `gemini-embedding-001`** | Gratis en el nivel gratuito (clave de AI Studio sin cuenta de facturación) | 3072 por defecto; admite 1536 y 768 con `outputDimensionality`, con poca pérdida de calidad | En el nivel gratuito, Google puede usar las entradas y salidas para mejorar sus productos. Google no publica las cuotas gratuitas en su documentación: se ven por proyecto en AI Studio. Varias fuentes hablan de unas 1.000 peticiones al día; está sin confirmar |
| **Voyage `voyage-4-lite`** | US$0,02 por millón de tokens, con 200 millones de tokens gratis | 1024 | Sin medio de pago, el límite es de 3 peticiones y 10.000 tokens por minuto (documentación oficial de MongoDB). Con medio de pago sube al nivel 1 |
| **OpenAI `text-embedding-3-small`** | US$0,02 por millón de tokens | 1536 | Pago por adelantado; no hay nivel gratuito |
| **Ollama** (`qwen3-embedding:0.6b`, `bge-m3`) | Gratis por uso | 1024 | Corre en una máquina propia: en la demo hace falta un servidor con memoria suficiente |

**Chat (por millón de tokens)**
- Claude Haiku 5.5 (`claude-haiku-5-5`): US$0,10 de entrada y US$0,50 de salida.
- Claude Sonnet 5.5: US$2 y US$10.
- Claude Opus 5.5: US$4 y US$20.
- Anthropic funciona con créditos de prepago, que caducan al año, y permite fijar límites de gasto.
- Gemini ofrece modelos Flash en el nivel gratuito, con las mismas condiciones de datos que sus embeddings y cuotas diarias bajas.

**Datos en Anthropic**
- La API no usa las entradas ni las salidas para entrenar por defecto.
- La retención estándar es de 30 días.

**pgvector**
- La última versión 0.8.x es la **0.8.7** (2026-10-05). Corrige un desbordamiento de búfer al construir índices IVFFlat (CVE-2026-103484).
- PGXN registra una **1.0.0** el 2026-12-08. No hay anuncio oficial en postgresql.org, y varios proyectos informan de que cambia valores por defecto de los recorridos iterativos de HNSW.
- La etiqueta flotante `pg17` de `pgvector/pgvector` ya apunta a la 1.0.0. Las etiquetas fijas `0.8.7-pg17` y `0.8.7-pg17-bookworm` siguen publicadas.
- HNSW admite como máximo 2000 dimensiones con el tipo `vector` y 4000 con `halfvec`.
- pgvector **no** es una extensión «de confianza» (*trusted*): solo un superusuario puede ejecutar `CREATE EXTENSION vector`.

**PostgreSQL 18**
- Trae `uuidv7()` nativo, la otra mitad de P-15.
- Su imagen oficial cambia el directorio de datos a `/var/lib/postgresql/18/docker` y el volumen a `/var/lib/postgresql`, así que el volumen de la 17 no sirve tal cual.

## Opciones

### 1. Embeddings (se usan desde `VD-S3-05`)

| Opción | Coste para el proyecto | A favor | En contra |
|---|---|---|---|
| **A. Gemini `gemini-embedding-001`, nivel gratuito, 768 dimensiones** | US$0. Sin cuenta de facturación no se puede generar ningún cargo | Integración nativa de Spring AI (sin código propio); buena calidad multilingüe; lotes de hasta 100 textos por petición, que ahorran cuota | Google puede usar el contenido para mejorar sus productos (en el nivel gratuito, también con revisión humana); las cuotas no están publicadas y pueden cambiar; hay que comprobar que el nivel gratuito está disponible en el país desde el que se usa |
| B. Voyage `voyage-4-lite`, 1024 | US$0 dentro de los 200 millones de tokens, que no se agotarían en el MVP | Es el proveedor de embeddings que recomienda Anthropic; buena calidad multilingüe | Spring AI no lo integra: hay que escribir y mantener un `EmbeddingModel` propio. Sin medio de pago, 10.000 tokens por minuto (un PDF grande tardaría unos 25 minutos y agotaría los reintentos), así que en la práctica pide registrar una tarjeta |
| C. OpenAI `text-embedding-3-small`, 1536 | Céntimos al mes, pero obliga a comprar crédito por adelantado | Integración nativa; sin código propio | Es un pago más, aunque pequeño; el contenido sale a un tercero |
| D. Ollama local, 1024 | US$0 por uso en desarrollo; en la demo, un servidor con memoria suficiente cuesta más al mes que las opciones A a C | Ningún dato sale de la infraestructura propia | Hay que instalar y operar Ollama; la calidad en español no está medida; encarece P-9 |

### 2. Modelo de lenguaje (se usa en el Sprint 4; se confirma en `VD-S4-01`)

| Opción | Coste estimado | A favor | En contra |
|---|---|---|---|
| **A. Claude Haiku 5.5** | ≈ US$0,0005 por respuesta; ≈ US$0,50 cada 1.000 respuestas. Un crédito de US$5 da para unas 10.000 | Muy barato y con un tope de gasto conocido de antemano; no entrena con los datos por defecto; integración oficial en Spring AI | Requiere comprar crédito de prepago (caduca al año); es una cuenta más si los embeddings son de Google |
| B. Gemini Flash, nivel gratuito | US$0 | Un solo proveedor y una sola clave para todo | Mismas condiciones de datos que la opción 1.A; cuotas diarias bajas y cambiantes: con varios usuarios el asistente puede quedarse sin respuesta a mitad del día |
| C. Modelo local con Ollama | US$0 por uso; servidor caro en la demo | Ningún dato sale | Calidad muy inferior en respuestas fundamentadas; necesita GPU o mucha CPU |

Claude Sonnet 5.5 y Opus 5.5 se descartan por coste para el MVP. El modelo es una propiedad, así que se puede subir de nivel si algún día hay presupuesto.

### 3. Versión de PostgreSQL y pgvector

| Opción | Resumen | A favor | En contra |
|---|---|---|---|
| **A. PostgreSQL 17 con pgvector 0.8.7** | Imagen `pgvector/pgvector:0.8.7-pg17-bookworm` en Compose y Testcontainers. | El cambio más pequeño: misma versión mayor y misma ruta del volumen. pgvector estable y con el último parche de seguridad de la 0.8. | La imagen pasa de Alpine a Debian (punto 6). `uuid_generate_v7()` sigue siendo propia. |
| B. PostgreSQL 18 con pgvector 0.8.7 | Imagen `pgvector/pgvector:0.8.7-pg18-bookworm`. | `uuidv7()` nativo; versión más reciente. | Cambian la ruta del volumen y el formato de datos: hay que volcar y restaurar o recrear. Hay que comprobar que el hosting de P-9 ofrece la 18. |
| C. PostgreSQL 17 con pgvector 1.0.0 | Etiqueta `1.0.0-pg17`. | Versión más nueva. | Tiene dos semanas, no hay anuncio oficial y hay informes de cambios de comportamiento por defecto. |

Las tres son gratuitas; el coste solo cambia con el hosting (P-9).

### 4. Volumen y coste estimados

Supuestos: unos 4 caracteres por token en español; fragmentos de 1.200 caracteres (unos 300 tokens).

**Embeddings**
- Un PDF en el límite de 1.000.000 de caracteres son unos 250.000 tokens y unos 830 fragmentos: 9 peticiones en lotes de 100.
- Una biblioteca de demostración de 100 documentos de 20.000 caracteres son unos 1.700 fragmentos: unas 20 peticiones por reindexación completa.
- Cada pregunta del Sprint 4 es una petición más.
- Con la opción 1.A cuesta US$0. Con las cuotas que citan las fuentes, unas 1.000 peticiones diarias, sobra para la demo.

**Chat (Sprint 4)**

Supuestos: unos 2.500 tokens de entrada (instrucciones, 5 fragmentos y la pregunta) y unos 500 de salida.

| Modelo | Por respuesta | 1.000 respuestas al mes |
|---|---|---|
| Haiku 5.5 | ≈ US$0,0005 | ≈ US$0,50 |
| Gemini Flash gratuito | US$0 | US$0, dentro de la cuota |
| Sonnet 5.5, solo como referencia | ≈ US$0,01 | ≈ US$10 |

## Decisión propuesta

### 1. Embeddings: opción A, Gemini `gemini-embedding-001` en el nivel gratuito, con 768 dimensiones

- **Integración:** Spring AI 2.1 (BOM `spring-ai-bom`) con el *starter* de embeddings de Google GenAI (`spring-ai-starter-model-google-genai-embedding`) y una clave de la API de Gemini. Solo se usa la interfaz `EmbeddingModel`.
- **Sin facturación:** el proyecto de Google se mantiene **sin cuenta de facturación**. Así no puede generar ningún cargo: agotar la cuota da errores 429, no facturas.
- **768 dimensiones:** el modelo admite reducir la salida con poca pérdida de calidad. Ocupa la cuarta parte que 3072, cabe en HNSW con el tipo `vector` y basta para el volumen del MVP.
- **Comprobar al implementar** que Spring AI 2.1 pasa la dimensión a `gemini-embedding-001`. Si no lo hiciera, la salida por defecto de 3072 se guardaría como `halfvec(3072)`, que también admite HNSW.
- **Cambiar de modelo** (por ejemplo, a Voyage u OpenAI si un día hay datos reales): se cambia la propiedad, se escribe una migración con la nueva dimensión y se reindexa todo. La tabla guarda el nombre del modelo de cada vector para detectar mezclas.

### 2. Modelo de lenguaje: Gemini Flash en el nivel gratuito (opción B, elegida por el responsable)

- **Elección del responsable:** sobre la recomendación inicial (Claude Haiku 5.5, opción A), el responsable eligió la opción gratuita.
- **Mismo proyecto de Google,** sin cuenta de facturación, y una sola clave para embeddings y chat.
- **Cuándo se concreta:** el modelo Flash concreto y los límites por organización se fijan en `VD-S4-01`, según lo que ofrezca entonces el nivel gratuito. En el Sprint 3 no se añade nada de chat.
- **Si la cuota diaria se agota,** el asistente responde que no está disponible por ahora. No se cambia a un modelo de pago sin una decisión nueva.

### 3. Política de datos

- **Qué sale y a dónde:**
  - Al proveedor de embeddings solo sale el texto de cada fragmento.
  - En el Sprint 4, al modelo de chat salen la pregunta y los fragmentos autorizados.
  - Nunca salen nombres de usuarios, correos, identificadores internos ni datos de otras organizaciones.
- **Solo datos de demostración**, sin excepciones. En el nivel gratuito de Gemini, Google puede usar y revisar el contenido. Antes de cargar datos reales habría que pasar a un nivel de pago o a otro proveedor, con una decisión nueva. El README y la guía de arranque lo dirán.
- **Registros:** ni los registros ni los mensajes de error guardan el contenido de los fragmentos, las preguntas ni las claves.
- **Los vectores son datos de la organización:** pueden revelar parte del texto, así que se guardan bajo RLS y no se exponen en la API.

### 4. Secretos, cuotas y configuración

- **Clave:** `GEMINI_API_KEY`, que se asigna a la propiedad de Spring AI (el nombre exacto se confirma al implementar). Se lee de variables de entorno, con valor vacío en `.env.example`, y nunca se sube al repositorio. El chat del Sprint 4 usará la misma clave.
- **Sin clave, la aplicación arranca igual.** El indexador detecta que no hay `EmbeddingModel` configurado (`spring.ai.model.embedding=none`), avisa una vez en el registro y no reclama trabajos. Los documentos quedan `PENDING` sin gastar intentos y se indexan en cuanto se configure la clave.
- **Cuota agotada (429):** se trata como fallo transitorio y usa los reintentos de ADR-0010 (1, 5 y 30 minutos). Si la cuota diaria se agota, el documento puede acabar `FAILED`; quien gestiona la biblioteca lo reindexa al día siguiente con `POST …/indexing`. Para la demo es aceptable; si molesta, se alarga la espera de los 429 en una decisión aparte.
- **Ahorro de cuota:** lotes de hasta 100 fragmentos por petición.
- **Pruebas:** usan un `EmbeddingModel` falso y determinista. No hay red ni clave.

### 5. Almacenamiento de los vectores (migración `V10`)

**Tabla nueva `knowledge.knowledge_chunk_embeddings`**
- **Columnas:**
  - `organization_id`;
  - `chunk_id`, que es la clave primaria;
  - `model` (`varchar` con `CHECK`);
  - `embedding vector(768) NOT NULL`;
  - `created_at`.
- **Clave foránea:** compuesta `(organization_id, chunk_id)` hacia `knowledge_chunks`, con `ON DELETE CASCADE`. Así, al reemplazar los fragmentos o borrar el documento, desaparecen sus vectores.
- **RLS:** `ENABLE` y `FORCE`, con la política estándar por `organization_id`. Los permisos del rol de aplicación los dan los valores por defecto del esquema.
- **Índice:** HNSW con `vector_cosine_ops`.

**Sin el `PgVectorStore` de Spring AI.** Crea su propia tabla con metadatos en JSON, sin RLS, sin claves compuestas y fuera de los esquemas por dominio. Los vectores se escriben y se leen con `JdbcTemplate`, pasando el vector como texto con `?::vector`, igual que `IndexingQueue`. No hay entidad JPA, y no hace falta `hibernate-vector`.

**Recuperación (Sprint 4):**
- Se une con `knowledge_documents` y se filtra por organización (explícito y por RLS), por `PUBLISHED` y por la visibilidad que permite el rol **antes** de ordenar por distancia.
- Para que el filtro no deje menos resultados de los pedidos, cada transacción fija `SET LOCAL hnsw.iterative_scan = relaxed_order`.

### 6. PostgreSQL 17 con pgvector 0.8.7 (opción 3.A)

- **Imagen:** `pgvector/pgvector:0.8.7-pg17-bookworm`, con etiqueta fija, en `compose.yaml` y en `TestDatabase` (con `asCompatibleSubstituteFor("postgres")`).
- **pgvector 1.x:** se evalúa más adelante con `ALTER EXTENSION vector UPDATE` en una migración.
- **P-15:** queda resuelto para el MVP con PostgreSQL 17 y `public.uuid_generate_v7()`. Pasar a PostgreSQL 18 y a `uuidv7()` se revisa con el hosting (P-9).
- **La extensión la crea el superusuario de inicialización.** Se añade `CREATE EXTENSION IF NOT EXISTS vector;` al script de `docker/postgres/initdb/`, que también usa Testcontainers. `V10` empieza con `CREATE EXTENSION IF NOT EXISTS vector`: si la extensión ya existe no hace nada; si falta, falla con un error claro de permisos en lugar de crear tablas a medias.
- **Volumen local:** el script de initdb no vuelve a ejecutarse sobre un volumen existente. Además, pasar de Alpine (musl) a Debian (glibc) cambia la biblioteca de ordenación del texto, y los índices de texto creados con la otra podrían quedar inconsistentes. Por eso se recomienda **recrear el volumen local de desarrollo** y volver a cargar los datos de demostración. Es una acción destructiva que ejecuta o autoriza el responsable.

### 7. Integración con la indexación de ADR-0010

**Paso 2, fuera de transacción:** tras extraer y fragmentar el texto, se calculan los embeddings en lotes de hasta 100 fragmentos.

**Fallos del proveedor:**

| Fallo | Tratamiento |
|---|---|
| Cuota agotada (429), error del servidor (5xx), tiempo agotado o red | Transitorio: usa los reintentos de ADR-0010 |
| Credenciales rechazadas (401/403) | Transitorio, con aviso en el registro, para que se recupere al corregir la clave |
| Entrada inválida (400) | `IndexingFailure` permanente |

**Paso 3:** en la misma transacción se guardan los fragmentos y sus vectores, y el documento se marca `INDEXED`. `INDEXED` pasa a significar «fragmentos con embeddings».

**Reindexación única:** `V10` devuelve a `PENDING` los documentos ya indexados y les crea un trabajo con una generación nueva, para que todos reciban sus vectores una vez.

## Consecuencias

- **Coste de la IA: US$0,** tanto embeddings como chat, sin cuenta de facturación y sin poder generar cargos.
- **Spring AI entra en el proyecto** con su BOM y el *starter* de embeddings de Google GenAI.
- **El contenido de los documentos sale a Google** y puede usarse para mejorar sus productos. Es aceptable solo con datos de demostración; con datos reales habría que tomar otra decisión.
- **La indexación depende de una cuota gratuita** que Google puede cambiar sin aviso. Si se queda corta, el camino es pasar a Voyage u OpenAI: una migración y una reindexación, no un rediseño.
- **Imagen nueva y volumen local recreado.** Hay que actualizar el README, `docs/ARRANQUE_LOCAL.md` y las pruebas de esquema; las tablas con RLS pasan de 8 a 9.

## Pruebas exigidas al implementar

- **Esquema desde una BD vacía:**
  - extensión `vector` presente;
  - columna de 768 dimensiones;
  - índice HNSW;
  - borrado en cascada desde fragmentos y documentos;
  - un vector no puede apuntar a un fragmento de otra organización (clave compuesta).
- **RLS con el rol de aplicación:**
  - sin contexto no hay vectores;
  - otra organización no los ve;
  - el contexto no se filtra a otra transacción.
- **Indexador con el `EmbeddingModel` falso:**
  - un documento acaba `INDEXED` con un vector por fragmento;
  - los lotes no superan los 100 fragmentos;
  - un 429 o un 5xx reintenta;
  - un 400 falla de forma permanente;
  - sin modelo configurado no se reclaman trabajos;
  - una generación antigua no guarda vectores.
- **Migración `V10`:** los documentos indexados antes quedan pendientes con un trabajo nuevo.
- **Arquitectura:** `ApplicationModulesTests` pasa; ningún controlador ve los vectores.

## Respuestas del responsable (2026-12-22)

«Todo lo que recomendaste, a excepción de las IA, las cuales todas deben ser gratuitas»:

1. **Embeddings:** todo gratuito de momento, hasta nuevo aviso. Gemini `gemini-embedding-001` en el nivel gratuito (1.A).
2. **Datos:** se aceptan las condiciones de datos del nivel gratuito, con la regla de usar solo datos de demostración.
3. **País:** Colombia. Figura en la lista oficial de regiones de la API de Gemini y de Google AI Studio, comprobada el 2026-12-22. Al crear la clave hay que confirmar en AI Studio que el proyecto está en el nivel gratuito.
4. **Chat:** el gratuito, Gemini Flash (2.B), en lugar de Claude Haiku 5.5.
5. **Base de datos:** PostgreSQL 17 con pgvector 0.8.7 (3.A).
6. **Volumen local:** se autoriza recrearlo.
7. **Vectores:** tabla propia `knowledge_chunk_embeddings` con RLS y `JdbcTemplate`, sin `PgVectorStore`.

## Notas de implementación (22-12-2026, `VD-S3-05`)

No cambian la decisión; explican cómo se aplicó.

- **Solo el modelo, sin el *starter*.** Se usa `spring-ai-google-genai-embedding` 2.1.1 sin `spring-ai-starter-model-google-genai-embedding`. La autoconfiguración de conexión del *starter* exige `api-key` o `project-id` al arrancar aunque se desactive el modelo, así que sin clave el backend no habría arrancado.
- **`EmbeddingModelConfiguration` construye el modelo solo si hay clave.**
  - Propiedades `vernudesk.knowledge.embeddings.api-key` (variable `GEMINI_API_KEY`) y `vernudesk.knowledge.embeddings.model` (`gemini-embedding-001`).
  - Sin reintentos internos (`RetryPolicy.withMaxRetries(0)`): los reintentos son los de la cola.
- **La dimensión llega a Gemini.** El modelo envía `outputDimensionality`, así que la columna es `vector(768)` y no hizo falta `halfvec`. En cambio, Spring AI 2.1.1 **no envía** el *task type* configurado (`RETRIEVAL_DOCUMENT`), aunque se guarda en las opciones. No afecta a la corrección: documentos y, en el Sprint 4, preguntas se calculan igual.
- **Errores del proveedor.** Se distinguen por `com.google.genai.errors.ApiException.code()`: un 400 es una `IndexingFailure` permanente («The embedding provider rejected the text of the document.»); el resto se relanza y lo reintenta la cola.
- **Pruebas sin red ni clave.** Las pruebas del indexador importan `FakeEmbeddingModel.Configuration`.
- **Reindexación única en `V10`.** La tabla de documentos fuerza RLS también sobre su dueño, así que la migración quita `FORCE` solo para el `UPDATE` y el `INSERT` en la cola y lo restaura antes de terminar, dentro de la misma transacción. `PostgreSqlIntegrationTests` comprueba que todas las tablas empresariales siguen con `FORCE`.
- **Regla de arquitectura.** `noControllerTouchesTheVectorsOrTheEmbeddingProvider`: ningún controlador depende de `ChunkEmbeddingStore`, de `ChunkEmbedder` ni de Spring AI.

## Notas de implementación (22-12-2026, `VD-S3-06`)

- **Búsqueda filtrada (VD-048).** `ChunkSearch` ordena por distancia coseno (`<=>`) con los filtros en la misma consulta: organización, documento publicado, visibilidad según el permiso y modelo actual.
- **Escaneo iterativo de HNSW.** Antes de la consulta se fija, solo para la transacción, `hnsw.iterative_scan = strict_order` (pgvector 0.8). Sin eso, el índice devuelve sus candidatos más cercanos y los filtros se aplican después, así que una búsqueda filtrada podía devolver menos resultados de los que existen.
- **Regla de arquitectura.** La misma prueba impide también que un controlador dependa de `ChunkSearch`.

## Preguntas que se plantearon

1. **Embeddings:** ¿A (Gemini gratuito, 768 dimensiones, recomendada), B (Voyage, gratis pero con adaptador propio y tarjeta registrada), C (OpenAI, céntimos con prepago) o D (Ollama local)?
2. **Condiciones de datos:** ¿se acepta que, en el nivel gratuito, Google pueda usar y revisar el contenido, con la regla de usar solo datos de demostración?
3. **Disponibilidad:** ¿desde qué país usarás la API de Gemini? Hay que comprobar en AI Studio que el nivel gratuito está disponible allí.
4. **Modelo de lenguaje (Sprint 4):** ¿Claude Haiku 5.5 como recomendación preliminar (unos US$0,50 cada 1.000 respuestas, con crédito de prepago), o tiene que costar exactamente cero (Gemini Flash gratuito)? Se confirma en `VD-S4-01`.
5. **Base de datos:** ¿A (PostgreSQL 17 con pgvector 0.8.7, imagen `pgvector/pgvector:0.8.7-pg17-bookworm`, recomendada), B (PostgreSQL 18) o C (pgvector 1.0.0)?
6. **Volumen local:** ¿autorizas recrear el volumen de desarrollo (se pierden los datos locales y se vuelven a cargar los de demostración), o prefieres volcar y restaurar?
7. **Almacenamiento:** ¿tabla propia `knowledge_chunk_embeddings` con RLS y `JdbcTemplate`, sin el `PgVectorStore` de Spring AI?
