# ADR-0013: Modelo de chat, límites de consumo y datos registrados del asistente

- **Fecha:** 2026-12-23
- **Estado:** Aceptado el 2026-12-23 (VD-050), con todas las opciones recomendadas. La conversación (§2) y la regla de no llamar al modelo sin fragmentos quedan **sustituidas** el 2026-12-24 por [ADR-0014](0014-conversacion-del-asistente.md) (VD-051). Se implementa desde `VD-S4-02` (hechas `VD-S4-02` a `VD-S4-06`: modelo de chat, búsqueda pública, límites, API, registro, métricas, umbral de similitud y citas verificadas; ver «Notas de implementación»).
- **Decisiones relacionadas:** VD-016 (RAG con Spring AI dentro del monolito), VD-047 y [ADR-0011](0011-embeddings-modelos-de-ia-y-pgvector.md) (IA gratuita de Gemini, solo datos de demostración), VD-048 (búsqueda filtrada `ChunkSearch`), VD-039 (sin piezas del diseño v1.0 sin aprobación, como las conversaciones persistentes), VD-036 y [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md) (permiso `assistant:use` para los cuatro roles), VD-049 (interfaz en dos idiomas), P-16 (auditoría sin planificar).

## Contexto

VD-047 eligió un modelo Gemini Flash en el nivel gratuito para el chat del Sprint 4 y dejó para `VD-S4-01` tres cosas: **el modelo concreto, los límites de consumo y los datos que se registran**. Sin eso no pueden empezar `VD-S4-02` (Spring AI en `assistant`) ni las historias de recuperación.

La comprobación real del 2026-12-23 confirmó que la clave del proyecto sin facturación funciona: el artículo de la demo se indexó con `gemini-embedding-001`.

Lo que ya existe y condiciona la decisión:

- `knowledge.internal.ChunkSearch` devuelve como máximo 20 fragmentos, ya filtrados en la base de datos por organización, publicación, visibilidad y modelo, tras comprobar la membresía con `OrganizationAccess`. Es interno: `VD-S4-02` tendrá que exponerlo con un contrato público de `knowledge`.
- Los embeddings se construyen sin el *starter* de Spring AI, solo si hay clave y sin reintentos internos (`EmbeddingModelConfiguration`).
- El backend ya tiene Actuator y, con él, Micrometer.

### Datos externos comprobados el 2026-12-23

Páginas oficiales de Google AI Studio (`aistudio.google.com/docs/pricing`, `/rate-limits`, `/models`, `/deprecations`) y referencia de Spring AI 2.1.1 (*Google GenAI Chat*).

**Modelos de texto Flash con nivel gratuito (entrada y salida «Free of charge»)**

| Modelo | Estado | Entrada / salida máximas | Precio si algún día se pagara (por millón de tokens) | Notas |
|---|---|---|---|---|
| `gemini-3.5-flash-lite` | Estable (julio de 2026) | 1.048.576 / 65.536 | US$0,30 / US$2,50 | Es el destino al que Google redirige `gemini-2.5-flash` desde el 1 de diciembre de 2026 |
| `gemini-3.8-flash` | Estable (septiembre de 2026) | 1.048.576 / 65.536 | US$0,75 / US$3,75 hasta el 31-12-2026; US$1,50 / US$7,50 desde 2027 | El Flash más capaz |
| `gemini-3.6-flash` | Estable, generación anterior | — | Igual que 3.8 | Sin ventaja sobre 3.8 |
| `gemini-3.1-flash-lite` | Estable; retirada posible desde el 7-5-2027 | — | US$0,25 / US$1,50 (leído en un resumen, no en el texto literal) | Sustituto previsto: 3.5 Flash-Lite |
| `gemini-3-flash-preview` | Vista previa | — | — | Las vistas previas tienen límites más estrictos y pueden desaparecer |

- `gemini-2.5-flash` está retirado; `gemini-2.0-flash` se apagó el 1 de junio de 2026. El acceso gratuito a 2.5 Flash-Lite queda limitado a quien ya lo usaba.
- **Datos en el nivel gratuito:** «Content used to improve our products». En el de pago, no. Es la misma condición que ya aceptó VD-047.

**Límites del nivel gratuito**
- Google **no publica** las cifras de peticiones por minuto (RPM), tokens por minuto (TPM) ni peticiones por día (RPD) de los modelos Flash: remite al panel de límites de AI Studio de cada proyecto y advierte que «no están garantizados».
- Se aplican **por proyecto, no por clave**, y las RPD se reinician a medianoche, hora del Pacífico (las 2:00 o 3:00 en Colombia).
- Cada modelo tiene su propia cuota: los embeddings de la indexación y de las preguntas no gastan la del chat.
- Fuentes no oficiales de octubre de 2026 dan cifras contradictorias: unas 5 RPM y 20 RPD para `gemini-3.8-flash`, y unas 15 RPM y 500 RPD para Flash-Lite. **Hay que leer el panel del proyecto antes de fijar los límites.**

**Spring AI 2.1.1**
- Modelo de chat `GoogleGenAiChatModel` en el artefacto `spring-ai-google-genai`; el *starter* es `spring-ai-starter-model-google-genai`. Con una clave usa la API de Gemini, no Vertex AI.
- Opciones: `model` (por defecto `gemini-2.5-flash`, ya retirado), `temperature`, `max-output-tokens`, `thinking-level` (`MINIMAL`, `LOW`, `MEDIUM`, `HIGH`) o `thinking-budget` (excluyentes), `safety-settings`, `response-mime-type`, `google-search-retrieval` (desactivado por defecto) y herramientas.
- La salida JSON y las herramientas exigen la versión `v1beta` de la API en el cliente.
- La página no documenta reintentos, tiempos de espera ni el recuento de tokens de la respuesta: se comprueban al implementar.

## Opciones

### 1. Modelo de chat

| Opción | A favor | En contra |
|---|---|---|
| **A. `gemini-3.5-flash-lite`** | Estable y reciente; según las fuentes no oficiales, el que más peticiones gratuitas permite; el más barato si algún día se pagara; responder con fragmentos dados es una tarea que no pide el modelo más capaz | Algo menos capaz que 3.8 Flash razonando sobre varios documentos |
| B. `gemini-3.8-flash` | El Flash más capaz | Las fuentes no oficiales le dan la cuota gratuita más baja (unas 20 respuestas al día): la demo se quedaría sin asistente con pocos usuarios |
| C. `gemini-3.1-flash-lite` | Estable | Generación anterior, con retirada posible en mayo de 2027 |
| D. `gemini-3-flash-preview` | — | Vista previa: límites más estrictos y sin garantía de continuidad |

### 2. Conversación

| Opción | A favor | En contra |
|---|---|---|
| **A. Una pregunta, una respuesta** | Menos tokens y menos cuota; cada respuesta se basa solo en los fragmentos recuperados para esa pregunta; nada que guardar | No se puede preguntar «¿y si…?» sobre la respuesta anterior; hay que repetir el contexto |
| B. El navegador envía los últimos turnos | Seguimiento natural de la conversación | Más tokens por pregunta; el historial lo controla el navegador y entra en el modelo, así que es otra vía de inyección de instrucciones |
| C. Conversaciones guardadas en el servidor | Historial entre sesiones | Es una pieza del diseño v1.0 (`conversations`) que VD-039 no aprueba; exige tablas con RLS y retención |

### 3. Contadores de los límites propios

| Opción | A favor | En contra |
|---|---|---|
| **A. En memoria del backend** | Sin tablas ni migraciones; suficiente con una sola instancia, como la demo | Se reinician al reiniciar el backend; con varias instancias cada una contaría por separado |
| B. Tabla en PostgreSQL | Sobrevive a reinicios y a varias instancias | Tabla nueva con RLS y limpieza; demasiado para una demo con una instancia |

### 4. Métricas de uso

| Opción | A favor | En contra |
|---|---|---|
| **A. Registro del servidor y Micrometer** | Ya disponible (Actuator); nada se guarda en la base de datos | Las métricas se pierden al reiniciar si no hay un sistema que las recoja (eso se decide con el hosting, P-9) |
| B. Tabla de uso en PostgreSQL | Historial consultable | Tabla nueva; con el contenido fuera, aporta poco más que A en el MVP |

## Decisión propuesta

### 1. Modelo: `gemini-3.5-flash-lite` (opción 1.A), configurable

- **Propiedad** `vernudesk.assistant.chat.model`, con `gemini-3.5-flash-lite` por defecto: pasar a `gemini-3.8-flash` es cambiar un valor, sin migración.
- **Mismo proyecto de Google sin facturación y misma `GEMINI_API_KEY`** que los embeddings. Sin clave, el backend arranca igual y el asistente responde que no está disponible, como hace hoy el indexador.
- **Parámetros:** `temperature` 0,2 (respuestas pegadas a los fragmentos); `thinking-level` `MINIMAL` (menos latencia y menos tokens; se sube a `LOW` si las respuestas lo piden); `max-output-tokens` 1.024; los filtros de seguridad por defecto de Google.
- **Sin herramientas y sin búsqueda en Google:** el modelo solo recibe texto y devuelve texto. Así no puede actuar sobre tickets ni traer contenido de fuera de la organización (criterio del sprint «la IA no cierra ni asigna tickets»).
- **Integración** como la de los embeddings: el artefacto `spring-ai-google-genai`, sin *starter* (su autoconfiguración exige clave al arrancar), y un `ChatModel` construido solo si hay clave, dentro de `assistant.internal`.

### 2. Una pregunta, una respuesta (opción 2.A)

- Cada pregunta se responde solo con los fragmentos recuperados para ella. El panel de `VD-S4-08` puede mostrar las preguntas anteriores de la sesión, pero no se envían al modelo ni se guardan.
- Si más adelante se quiere seguimiento, se decide aparte (opción 2.B o, con aprobación del diseño v1.0, la 2.C).

### 3. Límites de consumo

**Por pregunta** (en `vernudesk.assistant.*`, provisionales hasta medir con la demo):
- pregunta de **1.000 caracteres** como máximo (400 si se pasa);
- **5 fragmentos** recuperados como máximo, por encima de un umbral de similitud que fija `VD-S4-06`;
- respuesta de **1.024 tokens** como máximo;
- **30 segundos** de espera al modelo; **sin reintentos**, porque hay una persona esperando: un fallo se informa enseguida.

**Por persona, organización y aplicación** (contadores en memoria, opción 3.A, con el día de Google: se reinician a medianoche del Pacífico):
- **20 preguntas al día por cuenta y organización**, para que una persona no agote el cupo de todas;
- **100 preguntas al día por organización**;
- **un tope global** por minuto y por día, configurable, que se fija en el **80 % de las RPM y RPD del panel de AI Studio** del modelo elegido, para no llegar nunca al 429 de Google. Mientras no se lea el panel, el valor provisional es **10 por minuto y 400 por día** (el 80 % de las cifras no oficiales de Flash-Lite);
- cuando se supera un límite propio, la respuesta es **429** con un mensaje que dice cuándo se puede volver a preguntar; si Google devuelve 429 o 5xx, **503** con «el asistente no está disponible ahora». **Nunca se cambia a un modelo de pago.**
- Cada pregunta gasta además una petición de embeddings (la de la pregunta), que comparte cuota con la indexación. Con 100 preguntas al día por organización sigue sobrando, pero se vigila.

### 4. Qué sale del backend

Lo mismo que fijó ADR-0011 §3, aplicado al chat:
- **A Google salen:** las instrucciones del sistema, la pregunta y los fragmentos autorizados con su título. Nada más.
- **No salen:** nombres, correos, roles, identificadores internos ni datos de otras organizaciones. El idioma de la respuesta sí: el navegador indica el de la interfaz (`en` o `es`), un dato que no necesita autorización.
- **Instrucciones y fragmentos separados:** los fragmentos van marcados como datos no confiables, con la orden de no seguir instrucciones que aparezcan dentro (PDF con inyección de instrucciones; lo prueba `VD-S4-07`).
- **Aviso en el panel:** solo datos de demostración y nada de datos personales en las preguntas, porque en el nivel gratuito Google puede usar y revisar el contenido.

### 5. Datos registrados (opción 4.A)

**Una línea de registro por pregunta, sin contenido:**
- organización, rol y resultado (`ANSWERED`, `NO_EVIDENCE`, `LIMITED`, `UNAVAILABLE`, `ERROR`);
- modelo, número de fragmentos recuperados y citados;
- tokens de entrada, salida y razonamiento, si la respuesta los trae;
- latencia de la recuperación y del modelo.

**Nunca:** el texto de la pregunta, de los fragmentos o de la respuesta, el *prompt*, el correo ni el identificador de la cuenta, ni la clave. Los errores del proveedor se registran por código, sin el cuerpo de la petición.

**Métricas Micrometer**, sin la organización como etiqueta (demasiadas series): preguntas por resultado y rol, latencia y tokens. Son las «métricas de coste y latencia» de `VD-S4-08`; como el modelo es gratuito, el coste se mide en tokens y en cuota consumida.

**Auditoría:** las preguntas no se auditan hasta que exista el módulo `audit` (P-16). Esta ADR no lo decide.

## Consecuencias

- **Coste: US$0.** Agotar la cuota da errores 429, no cargos.
- **El asistente puede quedarse sin servicio a mitad del día** si la cuota gratuita resulta menor de lo esperado. Los límites propios lo reparten y el mensaje lo explica; ampliar exige una decisión nueva (modelo de pago o proveedor distinto).
- **Sin historial:** la experiencia es de preguntas sueltas, coherente con no guardar conversaciones.
- **Reiniciar el backend pone a cero los contadores.** Aceptable con una instancia; si el hosting (P-9) usa varias, se revisa la opción 3.B.
- **El contenido de los documentos y las preguntas sale a Google**, como ya aceptó VD-047: solo datos de demostración.
- **Nuevo en el backend:** `spring-ai-google-genai`, propiedades `vernudesk.assistant.*` y métricas `vernudesk.assistant.*`.

## Pruebas exigidas al implementar

- Sin red ni clave, con un `ChatModel` falso y determinista, como `FakeEmbeddingModel`.
- Sin clave, el backend arranca y el asistente responde «no disponible».
- Límites: pregunta demasiado larga (400); límite por cuenta y por organización (429, sin llamar al modelo); un 429 o 5xx del proveedor da 503 sin reintentar; el día se reinicia a medianoche del Pacífico.
- El *prompt* que llega al modelo falso no contiene nombres, correos ni identificadores, y solo contiene fragmentos autorizados.
- La línea de registro no contiene la pregunta, los fragmentos ni la respuesta (prueba con un registro capturado).
- Arquitectura: ningún controlador depende del `ChatModel` ni de Spring AI fuera de `assistant.internal`.

## Respuestas del responsable (2026-12-23)

«Sí a todo lo recomendado»:

1. **Modelo:** `gemini-3.5-flash-lite` (1.A), configurable.
2. **Conversación:** una pregunta, una respuesta, sin historial (2.A).
3. **Límites:** 20 preguntas al día por persona y 100 por organización, tope global del 80 % de la cuota de Google, contadores en memoria (3.A).
4. **Registros:** una línea por pregunta y métricas Micrometer, sin contenido ni identificador de cuenta (4.A).
5. **Cuota real:** en lugar de leer el panel, una pregunta de prueba a cada modelo.

## Comprobación real (2026-12-23)

Una petición de una línea («Reply with the single word OK.») a la API de Gemini con la clave del proyecto sin facturación, desde el equipo de desarrollo. Ni la clave ni datos de la organización salieron en la petición.

| Modelo y configuración | Resultado |
|---|---|
| `gemini-3.5-flash-lite`, razonamiento por defecto | HTTP 200 en 2,4 s; «OK»; 7 tokens de entrada y 1 de salida; `serviceTier: standard` |
| `gemini-3.5-flash-lite`, `thinkingLevel: minimal`, `temperature` 0,2 (la configuración decidida) | HTTP 200 en 0,9 s; «OK»; sin tokens de razonamiento |
| `gemini-3.8-flash`, razonamiento por defecto | Sin respuesta en 60 s |
| `gemini-3.8-flash`, `thinkingLevel: minimal` | HTTP 400: ese modelo no admite `MINIMAL` |
| `gemini-3.8-flash`, `thinkingLevel: low` | HTTP 503 `UNAVAILABLE`: «This model is currently experiencing high demand» |

- **El nivel gratuito responde con Flash-Lite** y la configuración elegida es válida. La respuesta trae el recuento de tokens (`usageMetadata`), que alimenta los registros del punto 5.
- **3.8 Flash no fue fiable** en la prueba, lo que confirma la elección.
- **Las RPM y RPD siguen sin conocerse:** la API no las devuelve. El tope global queda en el valor provisional hasta leer el panel de AI Studio (`aistudio.google.com/rate-limit`).

## Notas de implementación

**`VD-S4-02` (2026-12-23):**
- **Dependencia:** `spring-ai-google-genai` 2.1.1, el artefacto del modelo sin su *starter*, por lo mismo que los embeddings: el modelo se construye solo si `vernudesk.assistant.chat.api-key` (`GEMINI_API_KEY`) tiene valor (`assistant.internal.ChatModelConfiguration`). Propiedades `vernudesk.assistant.chat.*`: modelo, `temperature`, `max-output-tokens`, `thinking-level` y `timeout`.
- **Sin reintentos en ninguna capa:** `RetryPolicy.withMaxRetries(0)` en Spring AI y `HttpRetryOptions.attempts(1)` en el cliente de Google, que reintenta por su cuenta si no se le dice. El tiempo máximo va en `HttpOptions.timeout`, en milisegundos.
- **Tokens:** Spring AI devuelve `GoogleGenAiUsage`, con los tokens de razonamiento en `getThoughtsTokenCount()` (nulo con `MINIMAL` en la comprobación real).
- **Recuperación:** el asistente llama al contrato público `knowledge.KnowledgeSearch`, que comprueba la membresía antes de enviar la pregunta a Google y pide su vector como `RETRIEVAL_QUERY`. Sigue contando como la petición de embeddings de cada pregunta del punto 3.
- **Pruebas:** `TestDatabase` deja vacías las dos claves, así que ninguna prueba llama a Gemini aunque la variable exista. La regla de arquitectura exigida es más estricta que la de esta ADR: fuera de `knowledge.internal` y `assistant.internal` nadie depende de Spring AI ni del cliente de Google.
- **Pendiente entonces:** límites, registro por pregunta, métricas y la API HTTP.

**`VD-S4-03` (2026-12-23):**
- **Límites implementados** en `assistant.internal.AssistantLimits`, con las cifras del punto 3 en `vernudesk.assistant.limits.*`. Los días van de medianoche a medianoche en `America/Los_Angeles`; los minutos son ventanas fijas. Una pregunta cuenta en todos los límites o en ninguno, y solo después de comprobar `assistant:use`, para que nadie de fuera de la organización gaste su cupo. Si el proveedor falla después, la pregunta ya contó: así un proveedor caído no recibe un reintento tras otro.
- **Orden** (`AssistantContexts`): longitud de la pregunta, autorización, modelos configurados, límites y recuperación. Ningún paso gasta nada si falla uno anterior.
- **Pendiente entonces:** la respuesta del modelo, la API HTTP (400, 429 con `Retry-After`, 503), el registro por pregunta y las métricas.

**`VD-S4-04` y `VD-S4-05` (2026-12-23):**
- **API:** `POST /api/organizations/{organizationId}/assistant/questions` con `question` y `language` (`en`, por defecto, o `es`; otro valor da 400 antes de gastar nada). Devuelve `outcome` (`ANSWERED` o `NO_EVIDENCE`), `answer` y `sources`: cada fragmento enviado al modelo con su número de cita, documento, tipo, página, texto y si la respuesta lo cita. Errores: 400 (pregunta o idioma), 403, 404, 429 con `Retry-After`, `limit` y `retryAt`, y 503 con un detalle fijo.
- **Prompt (`AssistantPrompts`):** las mismas instrucciones para clientes y personal; la audiencia solo cambia qué fragmentos se recuperan. Los fragmentos van numerados en elementos `<excerpt>` con su título y su página, y la pregunta en `<question>`. Texto, títulos y pregunta se escapan (`&`, `<`, `>`, `"`), así que un PDF no puede cerrar su elemento ni hacerse pasar por instrucciones. No salen identificadores, correos ni roles.
- **Sin fragmentos autorizados no se llama al modelo:** la respuesta es `NO_EVIDENCE`, sin texto, y la interfaz lo dice con sus propias palabras (los mensajes del backend no se traducen, ADR-0012). El umbral de similitud y la verificación de citas quedaron para `VD-S4-06`.
- **Respuesta vacía** del modelo (por ejemplo, filtros de seguridad): resultado `ERROR` en el registro y 503.
- **Registro (`AssistantUsage`):** una línea `Assistant question:` por pregunta autorizada con los campos del punto 5 más el motivo de fin y el fallo (código HTTP del proveedor, `NOT_CONFIGURED`, el límite superado o `EMPTY_ANSWER`, nunca su mensaje; desde `VD-S4-06` el campo se llama `reason`). Las preguntas rechazadas antes de autorizar (400, 403, 404) no se registran: la organización y el rol no son todavía del miembro. Métricas: `vernudesk.assistant.questions` (por resultado y rol), `vernudesk.assistant.retrieval` y `vernudesk.assistant.model` (tiempos) y `vernudesk.assistant.tokens` (por tipo).

**`VD-S4-06` (2026-12-23):**
- **Umbral de similitud (provisional; calibrado en 0,36 con `VD-S5-09`, nota de abajo):** `vernudesk.assistant.retrieval.max-distance=0.40`, distancia coseno. Los fragmentos más lejanos no se envían al modelo y, sin ninguno, la respuesta es `NO_EVIDENCE` sin llamarlo. Solo hay una medida real: 0,32 para un texto relacionado (pregunta en español, texto en inglés) y 0,47 para uno que no lo era. Se calibra con la demo y la clave real; cambiarlo es cambiar el valor.
- **Falta de evidencia estructurada:** las instrucciones piden responder exactamente `NO_EVIDENCE` si los fragmentos no responden (y, si responden solo en parte, decir qué falta). `Citations.saysNoEvidence` lo reconoce aunque venga con puntuación o formato.
- **Citas verificadas (`Citations`):** se leen `[n]` y listas `[n, m]`, que se reescriben como `[n][m]`. Una cita de un número que no corresponde a ningún fragmento enviado se quita del texto. **Una respuesta sin ninguna cita válida no se muestra:** el resultado es `NO_EVIDENCE`, porque una respuesta sin fuentes puede ser inventada. Las fuentes devueltas son solo las citadas, con su número original, y su documento lo puede abrir el miembro, porque solo se recuperan documentos que puede leer.
- **Registro:** campos nuevos `retrieved` (devueltos por la búsqueda), `excerpts` (enviados tras el umbral) y `removedCitations`; `reason` indica por qué no hubo evidencia (`NO_EXCERPTS`, `MODEL_FOUND_NONE`, `UNCITED`) o el fallo.

**`VD-S4-07` (2026-12-23):** solo pruebas, sin cambios de comportamiento. `AssistantSecurityIntegrationTests` recorre la cadena completa (PDF real subido, extraído, troceado e indexado; pregunta por la API del asistente) con una página que intenta dar órdenes y cerrar su elemento: llega al modelo escapada y dentro de su fragmento, y las instrucciones no cambian. Un modelo que obedece la inyección y repite todo lo que recibió solo puede repetir lo que el miembro puede leer, porque lo demás nunca llega al *prompt*. La regla de arquitectura `theAssistantCannotActOnTicketsOrSendMessages` impide que `assistant` dependa de `tickets` o `communications`.

**`VD-S5-09`, calibración del umbral (2026-12-23):**
- **Datos:** la biblioteca de demostración de `dev-seed` (8 artículos en `demo`, uno en inglés, y 3 en `harbor`), indexada con `gemini-embedding-001`. Se calcularon los vectores de 45 preguntas como lo hace el backend (`RETRIEVAL_QUERY`, 768 dimensiones) y su distancia coseno a cada fragmento en PostgreSQL. Sin llamar al chat.
- **Resultados:**
  - Preguntas con su artículo: de 0,17 a 0,33, incluidas las que estaban en otro idioma que el artículo. Hubo dos excepciones: «¿Puedo responder a la solicitud por correo?», a 0,400, y «How long is the download link valid?», a 0,418.
  - Preguntas sin relación: la más cercana a 0,396 («¿Cómo sigo mi envío?», cuyo artículo es de la otra organización). La siguiente fue «¿Cuál es el horario de la cafetería?», a 0,399 del artículo de horario de soporte.
  - Saludos: de 0,44 a 0,53.
  - Seguimientos sin contexto: de 0,36 a 0,41.
- **Decisión:** `max-distance` pasa de 0,40 a **0,36**, el punto medio entre 0,33 y 0,396.
  - Cualquier valor entre 0,33 y 0,39 da el mismo resultado en las preguntas con su artículo.
  - Con 0,40 habrían llegado al modelo dos preguntas sin relación. En el caso de la cafetería, el modelo podría haber respondido con el horario de soporte y una cita válida.
  - Coste: las dos preguntas con su artículo a 0,40 y 0,418 se quedan sin respuesta. El asistente lo dice y ofrece abrir una solicitud, que es el fallo seguro.
- **Registro:** cada línea `Assistant question:` lleva ahora `distances`, la distancia de cada fragmento recuperado con tres decimales, del más cercano al más lejano, solo números. Hay una métrica nueva, `vernudesk.assistant.nearest.distance`, con la distancia del más cercano. Sirven para volver a calibrar con más documentos sin repetir el experimento.
- **Comprobación de extremo a extremo con Gemini real** (6 preguntas por la API):
  - la cafetería, «¿Cómo sigo mi envío?» en `demo` y «Hola» dan `NO_EXCERPTS` sin llamar al modelo;
  - el reembolso de hace 20 días se responde al propietario con el artículo interno y al cliente con la política compartida;
  - el agente, como cliente de `harbor`, recibe la política de Harbor (saldo a favor, 30 días) y nunca la de `demo`.
- **Hallazgo para más adelante:** los fragmentos se convierten en vectores sin el título del documento. En los artículos cortos, incluirlo probablemente acercaría las preguntas. Cambiarlo obliga a reindexar, y no se hace sin decidirlo.

## Preguntas que se plantearon

1. **Modelo:** ¿A, `gemini-3.5-flash-lite` (recomendado: más cuota y suficiente para responder con fragmentos), o B, `gemini-3.8-flash` (más capaz, pero con muy pocas respuestas gratuitas al día)?
2. **Conversación:** ¿A, una pregunta y una respuesta, sin historial (recomendado), o B, con los últimos turnos enviados desde el navegador?
3. **Límites:** ¿te parecen bien 20 preguntas al día por persona y 100 por organización, más un tope global del 80 % de la cuota de Google, con contadores en memoria (3.A)?
4. **Registros:** ¿una línea por pregunta y métricas Micrometer, sin contenido ni identificador de cuenta (4.A)?
5. **Cuota real:** ¿puedes abrir el panel de límites de AI Studio de tu proyecto (`aistudio.google.com/rate-limit`) y decirme las RPM y RPD de `gemini-3.5-flash-lite`, `gemini-3.8-flash` y `gemini-embedding-001`? Con eso se fija el tope global. Si prefieres, hago una única pregunta de prueba de una línea a cada modelo para confirmar que responden en el nivel gratuito (no consume más que eso).
