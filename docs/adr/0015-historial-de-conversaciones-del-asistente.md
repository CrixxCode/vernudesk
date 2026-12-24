# ADR-0015: Historial de conversaciones del asistente

- **Fecha:** 2026-12-24
- **Estado:** **Aceptado** el 2026-12-24 (VD-052), con todas las opciones recomendadas, e **implementado** el mismo día con la lista dentro del panel (prototipo A). Sustituye en parte ADR-0014: el campo `history` y «no se guarda nada en el servidor». La purga es provisional: ver «Notas de implementación» y P-18.
- **Historia:** `VD-S5-13` (Sprint 5), antes del correo (`VD-S5-01`).
- **Origen:** el responsable preguntó el 2026-12-24 dónde ver el historial de conversaciones y pidió la propuesta.
- **Decisiones relacionadas:**
  - VD-039: las conversaciones guardadas son una pieza del diseño de datos v1.0, así que este ADR pide su aprobación expresa.
  - VD-051 y [ADR-0014](0014-conversacion-del-asistente.md): historial de 4 turnos y opción 1.C.
  - VD-050 y [ADR-0013](0013-modelo-de-chat-limites-y-registros-del-asistente.md): límites y registros sin contenido.
  - VD-047 y [ADR-0011](0011-embeddings-modelos-de-ia-y-pgvector.md): solo datos de demostración.
  - [ADR-0010](0010-indexacion-asincrona-de-documentos.md): contexto RLS para trabajos en segundo plano.
  - VD-036 y [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md): matriz de permisos v1.
  - Diseño de datos: [`DATA_DICTIONARY.md`](../database/DATA_DICTIONARY.md) (`ai_conversations` y `ai_messages`) y [`DATA_RETENTION.md`](../database/DATA_RETENTION.md).

## Contexto

Desde VD-S5-12 el asistente sigue la conversación, pero solo mientras el panel está abierto. Al recargar la página, cambiar de organización o pulsar «Nueva conversación», todo se pierde. En el servidor solo queda un registro técnico de cada pregunta, sin su texto.

Guardar conversaciones cambia el riesgo del asistente. Hoy no guarda contenido de nadie. Con historial, VernuDesk conservaría preguntas y respuestas que pueden contener datos de las personas o de documentos internos. Por eso hay que decidir:
- qué se guarda;
- quién puede leerlo;
- cuánto tiempo se conserva y cómo se borra;
- qué pasa cuando cambian los permisos de quien lo escribió.

El diseño de datos v1.0 prevé `ai_conversations` y `ai_messages`, con título, archivo, borrado lógico, tipo de asistente y ticket seleccionado, además de tablas de fragmentos recuperados, citas y valoraciones. Esta propuesta toma solo lo mínimo de ese diseño. Las diferencias se explican en «Desviaciones del diseño de datos».

Lo que no cambia, se elija lo que se elija:
- Gemini sigue recibiendo como mucho los últimos 4 turnos (ADR-0014).
- El historial guardado no sale de PostgreSQL.
- Los límites de preguntas de ADR-0013 siguen igual.

## Opciones

### 1. Dónde se guarda

| Opción | A favor | En contra |
|---|---|---|
| A. No se guarda (hoy) | Cero datos que proteger | No hay historial |
| B. En el navegador (`localStorage`) | Sin tablas ni servidor | AGENTS.md prohíbe datos de sesión en `localStorage`. Queda en equipos compartidos, no pasa de un dispositivo a otro y no se puede borrar al perder la membresía |
| **C. En PostgreSQL, versión mínima** | Funciona entre sesiones y dispositivos, con RLS, borrado y retención controlados por el servidor | Esquema nuevo, una migración, un trabajo de purga y una vista nueva en el panel |
| D. El diseño v1.0 completo | Trazabilidad total: fragmentos, citas, valoraciones y tipos de asistente | Unas 6 tablas más sin un uso concreto en el MVP |

### 2. Quién puede leer una conversación

| Opción | A favor | En contra |
|---|---|---|
| **A. Solo su autor, en esa membresía** | Privado por defecto; no traslada nada entre organizaciones ni entre membresías | Un administrador no puede revisar el uso, pero las métricas sin contenido ya lo cubren |
| B. El autor, y además `OWNER` y `ADMIN` de la organización | Supervisión | Lo que un cliente escribe al asistente pasa a leerlo el personal sin que lo espere. Habría que avisarlo y añadir un permiso nuevo a la matriz v1 (VD-036) |

La conversación pertenece a la **membresía** (`membership_id`), no a la cuenta. Si alguien sale de la organización y vuelve a entrar más tarde, empieza sin historial. Una cuenta con membresías en varias organizaciones tiene historiales separados, como exige AGENTS.md §8.

**Defensa en la base de datos:**
- **RLS por organización:** como todas las tablas empresariales. El filtro por autor va en cada consulta y se prueba con casos negativos. **Recomendada.**
- **Además, RLS por autor** (`membership_id`): exige fijar en la misma transacción un contexto nuevo, la membresía actual, que hoy no existe. Habría que ampliarlo en `organizations` (ADR-0004 solo usa el de la cuenta para leer membresías). Es más seguro y más trabajo. Queda como pregunta.

### 3. Qué pasa si cambian los permisos del autor

Una respuesta guardada puede resumir un documento interno. Si el autor pasa de `AGENT` a `CUSTOMER`, su historial le seguiría mostrando contenido que ya no puede leer.

| Opción | Efecto |
|---|---|
| **A. Cada conversación guarda la audiencia con la que se creó** (`STAFF` o `CUSTOMER`) | Se lista y se abre solo si la audiencia actual del autor es la misma o más amplia; si no, queda oculta hasta que la purga la borre. Sin membresía activa, nada (404, como hoy) |
| B. Borrar las conversaciones al cambiar el rol | Exige que `organizations` avise del cambio de rol, con un evento que hoy no existe |
| C. No hacer nada | El autor conserva contenido interno tras perder el acceso. Inaceptable |

### 4. Qué se guarda de cada turno

Solo los turnos terminados, igual que la memoria del panel: respondidos, de conversación o sin evidencia. Los errores, los límites y las preguntas no válidas no se guardan.

| Opción | A favor | En contra |
|---|---|---|
| A. Pregunta y respuesta, sin fuentes | Lo más simple | La evidencia, que es lo que distingue al asistente, no se puede revisar |
| B. Además, una copia de los pasajes citados | Se ve exactamente lo que se citó | Conserva texto de documentos que después se despublicaron, se editaron o dejaron de ser visibles. Duplica contenido de la biblioteca |
| **C. Además, referencias a las fuentes, resueltas al abrir** | Al abrir, el pasaje se lee del fragmento actual y solo si el documento sigue publicado y visible para el lector. Si no, se muestra «Esta fuente ya no está disponible» | Si el documento cambió, el fragmento ya no existe (VD-048) y la cita queda sin pasaje. Hace falta un método nuevo en el contrato público de `knowledge` |

Con C se guardan:
- la pregunta;
- la respuesta, o nada si fue sin evidencia;
- el resultado (`ANSWERED`, `CONVERSATION` o `NO_EVIDENCE`);
- el idioma;
- por cada fuente: número, documento, fragmento, título, tipo y página.

El texto de la respuesta sí se conserva aunque el documento cambie: es lo que el autor ya vio, y la regla 3.A cubre el caso de perder el acceso.

### 5. Cuánto tiempo y cuántas

| Opción | A favor | En contra |
|---|---|---|
| **A. 30 días desde el último mensaje, con purga automática** | Retención acotada y coherente con [`DATA_RETENTION.md`](../database/DATA_RETENTION.md) | Necesita un trabajo en segundo plano (punto 6) |
| B. Sin caducidad; solo borra el autor | Sin trabajo en segundo plano | Los datos de quien deja de entrar se quedan para siempre |
| C. Purga solo cuando el autor vuelve a entrar | Sin trabajo en segundo plano | Mismo problema que B para quien no vuelve |

Topes propuestos, además de la caducidad:
- **50 conversaciones por membresía.** Al crear la 51.ª se borra la más antigua.
- **100 turnos por conversación.** Al llegar al tope, el servidor responde `409` y el panel propone empezar otra. Con 20 preguntas al día por persona se tarda al menos 5 días en llegar.

El borrado es **físico**, sin papelera ni borrado lógico. El autor puede borrar una conversación o todas.

### 6. Cómo se purga

Sin contexto, RLS no devuelve filas, así que la purga tiene que trabajar organización por organización.

| Opción | A favor | En contra |
|---|---|---|
| **A. Un trabajo diario recorre las organizaciones activas** | Fija el contexto de cada una con `BackgroundOrganizationContext` y borra lo caducado. Reutiliza el mecanismo de ADR-0010 | Amplía la excepción de ADR-0010: hoy la organización sale de una fila de la cola; aquí saldría de la lista de organizaciones activas, también escrita por el backend. Necesita un método nuevo en `organizations` para listar sus identificadores |
| B. Una tabla sin RLS con identificadores y fechas de caducidad, como `indexing_jobs` | El trabajo no necesita la lista de organizaciones | Una segunda tabla empresarial sin RLS, más difícil de justificar que la cola |

Las conversaciones de una organización suspendida no se purgan mientras siga suspendida, porque `BackgroundOrganizationContext` solo acepta organizaciones activas. Se resolverá con el proceso de eliminación de organizaciones (gobierno de datos), que aún no existe.

### 7. Cómo se reanuda una conversación

| Opción | A favor | En contra |
|---|---|---|
| **A. El panel envía `conversationId` y el servidor lee los últimos 4 turnos de la base de datos** | El historial ya no lo controla el navegador, así que desaparece el riesgo descrito en ADR-0014 (1.A). El campo `history` se retira | Cambia el contrato de VD-S5-12; solo lo usa nuestro panel |
| B. El navegador sigue enviando `history` y el servidor además guarda | Sin cambios en la pregunta | Dos fuentes de verdad y la misma superficie de manipulación que hoy |

### 8. Cómo se ve en el panel

El historial necesita una vista nueva, así que primero se prepararían dos prototipos clicables, como en VD-S4-08 y VD-S5-12:

- **A · Lista dentro del panel:** un botón «Conversaciones» en la cabecera sustituye el hilo por la lista (título, fecha relativa y número de mensajes), con «Volver», buscar por título y borrar.
- **B · Menú desplegable:** un menú con Angular Aria, como el antiguo «Earlier questions», con las 10 más recientes y «Ver todas».

En las dos:
- La conversación abierta se reanuda donde se dejó.
- «Nueva conversación» crea otra, sin borrar nada.
- Una cita cuya fuente ya no está disponible lo dice en su pestaña.
- El aviso del pie añade: «Tus conversaciones se guardan 30 días y solo las ves tú».

El título es la primera pregunta, cortada a 80 caracteres. No se pide al modelo, para no gastar cuota.

## Decisión

1. **Guardar en PostgreSQL la versión mínima (1.C)**, en un esquema nuevo, `assistant`, propiedad del módulo `assistant`:
   - `assistant.conversations`: `id`, `organization_id`, `membership_id`, `audience`, `title`, `turn_count`, `created_at` y `last_message_at`.
   - `assistant.conversation_turns`: `id`, `organization_id`, `conversation_id`, `position`, `question`, `answer` (puede ser nula), `outcome`, `language`, `sources` (`JSONB` con las referencias) y `created_at`.
   - Las dos con RLS por organización (`ENABLE` y `FORCE`), `UNIQUE (organization_id, id)` y claves foráneas compuestas.
   - `ON DELETE CASCADE` de la conversación a sus turnos.
   - Migración `V11`.
2. **Solo el autor, en esa membresía (2.A)**, con el filtro por membresía en cada consulta y pruebas negativas. La RLS por autor queda como pregunta.
3. **Audiencia guardada (3.A):** una conversación creada como personal no se muestra a un autor que ahora es cliente.
4. **Referencias a las fuentes, resueltas al abrir (4.C)**, con un método nuevo en el contrato público de `knowledge` que devuelve los pasajes actuales solo de documentos publicados y visibles para la audiencia.
5. **30 días desde el último mensaje, 50 conversaciones y 100 turnos, con borrado físico (5.A).**
6. **Purga diaria por organización activa (6.A)**, ampliando la excepción de ADR-0010 en este ADR y en AGENTS.md §6.
7. **`conversationId` en lugar de `history` (7.A).**
8. **Dos prototipos del panel antes de construir (8).**

**Permisos:** todo usa `assistant:use`, que ya tienen los cuatro roles. La matriz v1 no cambia.

**API:** todo bajo `/api/organizations/{id}/assistant`, con `OrganizationAccess.require(..., ASSISTANT_USE)` y respuesta `404` para lo que no es del autor:
- `POST /questions`: acepta `conversationId` (opcional) y devuelve el `conversationId` con la respuesta. Sin él, crea una conversación.
- `GET /conversations`: lista paginada, la más reciente primero.
- `GET /conversations/{conversationId}`: los turnos, con las fuentes resueltas.
- `DELETE /conversations/{conversationId}` y `DELETE /conversations`.

**Registro:** el registro de ADR-0013 sigue sin contenido. No se registra el `conversationId`. Las altas y los borrados tampoco se auditan, porque no hay módulo `audit` (P-16).

## Desviaciones del diseño de datos

Respecto a `ai_conversations` y `ai_messages` de [`DATA_DICTIONARY.md`](../database/DATA_DICTIONARY.md):
- **`membership_id` en lugar de `user_id`:** el historial no pasa de una membresía a otra.
- **Sin `assistant_type_id` ni tablas de tipos:** hay un solo asistente, y la audiencia (`STAFF` o `CUSTOMER`) basta.
- **Sin `selected_ticket_id`:** el asistente no trabaja sobre tickets.
- **Sin `archived_at` ni `deleted_at`:** borrado físico y purga, con menos datos que conservar.
- **Turnos en lugar de mensajes por rol:** cada fila es una pregunta con su respuesta, que es lo que el panel muestra y lo que el modelo recibe.
- **Fuentes en `JSONB`** en lugar de `ai_message_citations` y `ai_message_retrievals`: solo se leen junto a su turno y nunca se consultan por separado. Los tokens y las distancias siguen solo en el registro y las métricas.

## Consecuencias

- **Privacidad:** VernuDesk empieza a guardar contenido escrito por las personas en el asistente. La regla de usar solo datos de demostración (VD-047) sigue vigente, y el aviso del panel lo recordará. Si algún día hay datos reales, habrá que revisar la retención y añadir la exportación y el borrado a petición (gobierno de datos).
- **Seguridad:** la RLS y las consultas por organización y membresía impiden leer conversaciones ajenas. La regla de audiencia evita conservar contenido interno tras perder el acceso. El historial que llega al modelo sale de la base de datos, no del navegador.
- **Trabajo, del orden de una historia grande, divisible en dos:**
  - backend: migración, entidades, cuatro endpoints, el método de `knowledge`, el de `organizations` y la purga;
  - interfaz: prototipos, lista, reanudar, borrar y traducciones.
  - Además hay que actualizar `dev-seed` y `DemoSeedIntegrationTests` si cambia el esquema, aunque `dev-seed` no necesita conversaciones de ejemplo.
- **Módulos:** `assistant` sigue dependiendo solo de `organizations` y `knowledge`. `ApplicationModulesTests` tiene que seguir prohibiendo que un controlador dependa de `BackgroundOrganizationContext`.
- **Cuota de Gemini:** no cambia; sin títulos generados ni resúmenes.

## Pruebas exigidas al implementar

- Migración desde una base de datos vacía. RLS con el rol de aplicación: otra organización, sin contexto, y un contexto que no pasa a otra transacción.
- Un miembro no lista, no abre, no continúa y no borra conversaciones de otro miembro de la misma organización. Una cuenta no ve en la organización B lo que escribió en la A. Un operador de plataforma recibe 404.
- Un autor que pasa de agente a cliente deja de ver sus conversaciones de personal y conserva las de cliente.
- Una fuente cuyo documento se despublicó, se volvió interno o cambió aparece como no disponible, sin su pasaje.
- Al reanudar, el modelo recibe los últimos 4 turnos guardados y el servidor ignora lo que envíe el navegador.
- Topes: la conversación 51 borra la más antigua; el turno 101 responde 409.
- La purga borra lo caducado de cada organización activa y nada más.
- El registro no contiene preguntas, respuestas ni títulos.
- Panel: lista, reanudar, borrar una o todas, estados vacíos y de error, traducciones y auditoría de diseño.

## Respuestas del responsable (2026-12-24)

Respuesta literal: «sí a todo lo recomendado, prepara los prototipos».

1. Conversaciones en PostgreSQL, versión mínima (1.C).
2. Solo su autor, en esa membresía (2.A).
3. RLS solo por organización, con el filtro por membresía en cada consulta y pruebas negativas.
4. 30 días, 50 conversaciones y 100 turnos (5.A).
5. Purga diaria por organización activa (6.A).
6. Fuentes resueltas con los permisos actuales (4.C).
7. Dos prototipos del panel, en [`design/assistant-history/`](../design/assistant-history/index.html).
8. **Cuándo:** esta pregunta no tenía opción recomendada y quedó abierta ese día. Ese mismo día, después de ver los prototipos, el responsable respondió: «la lista dentro del panel, antes del correo, impleméntala». Elige el prototipo A, descrito en [`design/assistant-history/direction-approved.md`](../design/assistant-history/direction-approved.md), y hacer `VD-S5-13` antes de `VD-S5-01`.

## Preguntas que se plantearon

1. **¿Se guardan las conversaciones?** En PostgreSQL con la versión mínima (1.C, recomendada), el diseño completo (1.D) o seguir sin guardar (1.A).
2. **¿Quién las lee?** Solo su autor (2.A, recomendada), o también `OWNER` y `ADMIN` (2.B, con un permiso nuevo en la matriz v1).
3. **¿RLS también por autor?** Sí, con el contexto nuevo de membresía (más seguro y más trabajo), o solo por organización con filtros y pruebas (recomendada).
4. **¿Retención?** 30 días desde el último mensaje, 50 conversaciones y 100 turnos (5.A, recomendada), u otros valores.
5. **¿Purga?** Diaria por organización activa, ampliando la excepción de ADR-0010 (6.A, recomendada), o con una tabla sin RLS (6.B).
6. **¿Fuentes al abrir una conversación antigua?** Resueltas con los permisos actuales (4.C, recomendada), una copia de los pasajes (4.B) o sin fuentes (4.A).
7. **¿Preparo los dos prototipos del panel** (lista dentro del panel o menú desplegable) antes de construir?
8. **¿Cuándo?** Antes del correo (`VD-S5-01`), después, o en el Sprint 6.

## Notas de implementación (2026-12-24)

**Base de datos (`V11__assistant_conversations.sql`):**
- Esquema `assistant`, propiedad del dueño, con los permisos por defecto para el rol de aplicación y sin `TRUNCATE`.
- `conversations` y `conversation_turns`, con RLS (`ENABLE` y `FORCE`) por organización, `UNIQUE (organization_id, id)` y claves foráneas compuestas hacia la membresía y hacia la conversación. La de los turnos lleva `ON DELETE CASCADE`.
- Restricciones:
  - audiencia `STAFF` o `CUSTOMER`;
  - título de 1 a 80 caracteres;
  - de 0 a 100 turnos, y posición de 1 a 100, única en su conversación;
  - pregunta de 1 a 1.000 caracteres;
  - respuesta nula si y solo si el resultado es `NO_EVIDENCE`, con 20.000 caracteres como máximo; con 1.024 *tokens* de salida, el modelo no llega a ese límite;
  - idioma `en` o `es`;
  - fuentes en un *array* `JSONB`, vacío salvo en `ANSWERED`.
- Índices por membresía y último mensaje (la lista) y por organización y último mensaje (la purga).

**Backend (`assistant.internal`):**
- `ConversationStore` usa SQL con `JdbcTemplate` y se ejecuta siempre dentro de la transacción de quien lo llama. Cada consulta filtra por organización y membresía, oculta las conversaciones de personal a quien ahora es cliente e ignora las caducadas.
- `Conversations` aplica las reglas:
  - el tope de 50, que borra la más antigua antes de crear otra;
  - el de 100 turnos, con bloqueo de la fila al añadir un turno;
  - el título, que es la primera pregunta en una línea, cortada a 80 caracteres con «…»;
  - la purga.
- La pregunta comprueba el acceso y lee la conversación en una misma transacción de solo lectura, antes de la cuota: 404 si no es del miembro y 409 si está llena. Al terminar, guarda el turno en otra transacción que vuelve a llamar a `require`. Errores, límites y preguntas no válidas no se guardan.
- `history` desaparece de `QuestionRequest`; si llega, se ignora. Lo prueba `theSavedTurnsAreTrimmedAndWhatTheBrowserSendsIsIgnored`.
- Endpoints nuevos: `GET /conversations`, `GET /conversations/{id}`, `DELETE /conversations/{id}` (204) y `DELETE /conversations` (204). Todos usan `assistant:use` y están documentados en OpenAPI.
- `knowledge` gana `KnowledgeSearch.passages(organizationId, chunkIds)`, que no necesita modelo de embeddings. Antes de buscar comprueba la membresía con `requireAny` sobre los permisos de conocimiento, y luego aplica en SQL los mismos filtros que la búsqueda: organización, publicación y visibilidad. `assistant` sigue dependiendo solo de `organizations` y `knowledge`.
- El registro de cada pregunta no cambia: no lleva contenido, títulos ni `conversationId`. Lo prueba `theLogsKeepNoQuestionAnswerTitleOrConversation`.

**Desviaciones respecto a este ADR:**
- **Purga (6.A), provisional:** no se puede listar las organizaciones activas, porque la RLS de `organizations.organizations` solo muestra la organización fijada o aquellas de las que la cuenta es miembro. Hacerlo exigiría una función que salte la RLS, que sería una excepción nueva. En su lugar:
  - las lecturas ignoran lo caducado;
  - lo caducado de una organización se borra cuando uno de sus miembros usa el asistente, como mucho una vez al día por organización e instancia, con el contexto ya autorizado.
  
  Si nadie vuelve a usarlo, las filas caducadas se quedan, aunque nunca se muestran. No se añadió ningún método a `organizations` y AGENTS.md §6 no cambia. Decisión pendiente: P-18.
- **Fuentes (4.C):** se guardan solo el número, el documento y el fragmento. El título, el tipo y la página se leen del fragmento actual al abrir. Solo se mostrarían si la fuente sigue disponible, y en ese caso el fragmento ya los trae, así que guardarlos no aportaba nada y conservaba más datos.
- **Lista sin paginar:** devuelve como mucho 50 conversaciones, el mismo tope que se guarda.
- **«Borrar todas»** borra también las conversaciones ocultas del miembro: las de personal si ahora es cliente, y las caducadas sin purgar.
- **Concurrencia del tope de 50:** dos preguntas nuevas simultáneas del mismo miembro podrían dejar 51 conversaciones; la siguiente creación vuelve a 50. El tope de 100 turnos sí está protegido por el bloqueo y por la unicidad de la posición.

**Interfaz (direction A):**
- Un botón «Conversations» (reloj) en la cabecera sustituye el hilo por la lista, sin el cuadro de pregunta. La lista tiene:
  - búsqueda por título que ignora mayúsculas y acentos;
  - grupos Today, Yesterday, Previous 7 days y Earlier, según la hora local;
  - fecha relativa con `Intl.RelativeTimeFormat`;
  - la conversación abierta marcada;
  - borrado de una o de todas, con confirmación en línea y el foco en «Cancel»;
  - estados de carga, vacío, sin coincidencias y error.
- <kbd>Esc</kbd> vuelve al hilo; si hay una confirmación abierta, primero la cancela.
- Una conversación abierta muestra «From your history · last message …» y continúa al preguntar.
- Una cita cuya fuente ya no está disponible lo dice en su pestaña y en su pasaje.
- Un 409 muestra «This conversation is full». Un 404 al continuar muestra «This conversation isn't available anymore». Los dos ofrecen «New conversation».
- El aviso del pie añade la retención.

**Pruebas:**
- `ConversationSchemaIntegrationTests`: restricciones y RLS con el rol de aplicación (otra organización, sin contexto, sin fuga a otra transacción, filas que no se pueden mover).
- `ConversationsIntegrationTests`:
  - otro miembro, otra organización, la misma cuenta en otra organización y el operador;
  - cambio de audiencia;
  - fuentes despublicadas, que pasaron a internas o que cambiaron;
  - los dos topes y la purga;
  - el registro.
- `ConversationTests`: el título y las referencias.
- Adaptadas a `conversationId`: `AssistantAnswersIntegrationTests` y `AssistantSecurityIntegrationTests`.
- `PostgreSqlIntegrationTests`: V11, el dueño del esquema y RLS en las tablas nuevas.
- Frontend: servicio, reglas y panel.

**Validación con el backend y Gemini reales (2026-12-24):** organización `demo` y `harbor` de los datos de demostración, `V11` aplicada al arrancar. 8 preguntas llegaron a Gemini: 6 por la API y 2 en el panel.
- **Continuidad:** una pregunta nueva devuelve su `conversationId`. Un seguimiento sin repetir el tema («¿Y cuánto tarda en llegar el dinero?») se respondió con el mismo artículo, y un agradecimiento dio `CONVERSATION`. El registro mostró `historyTurns` 0, 1 y 2, leídos de la base de datos.
- **Lista y detalle:** título (la primera pregunta), número de turnos y fechas. Al abrirla, los tres turnos, con la fuente disponible en los respondidos y ninguna en el agradecimiento.
- **Aislamiento (todo 404):**
  - el cliente de `demo` no pudo abrir, continuar ni borrar la conversación del propietario;
  - el agente no ve las del propietario;
  - el propietario de `harbor` recibió 404 con el identificador de `demo` en su propia organización y en la de `demo`, y también al continuarla;
  - la misma cuenta (`agent@`, cliente en `harbor`) no ve en `harbor` lo de `demo`;
  - el operador de plataforma no tiene acceso;
  - sin sesión, 401.
  
  Las preguntas rechazadas con 404 no gastaron cuota ni llegaron a la búsqueda ni a Gemini: no aparecen en el registro.
- **Fuente no disponible:** con el artículo citado por el cliente pasado a borrador (mismo título y texto, así que sus fragmentos se conservan, VD-048), el cliente abrió su conversación y la fuente llegó como `available: false`, solo con el número. Al volver a publicarlo, la fuente volvió a estar disponible y el documento siguió indexado.
- **Base de datos** (consulta de solo lectura): las fuentes de cada turno son solo `number`, `document_id` y `chunk_id`, sin pasajes. Las dos tablas tienen `relrowsecurity` y `relforcerowsecurity`.
- **Registro:** sin preguntas, respuestas, títulos ni `conversationId`.
- **Panel** (`ng serve` con el backend real, Chrome sin interfaz, español): lista con la conversación creada por la API («Hoy», «hace 2 minutos · 3 preguntas») y el foco en la búsqueda. Al abrirla: «De tu historial · último mensaje hace 2 minutos», los tres turnos, la evidencia de la última respuesta con fuentes abierta y el foco en el cuadro de pregunta. Después, un seguimiento en esa conversación, una conversación nueva con un saludo, la lista con las dos («Abierta ahora» en la actual y 4 preguntas en la otra) y el borrado con confirmación y el foco en «Cancelar». Capturas `real-*.png` en `docs/design/assistant-history/screenshots/`.

**Observación de la validación (comportamiento de ADR-0014), corregida con VD-053:** la segunda búsqueda une la pregunta nueva con la **pregunta anterior**, aunque esta fuera un saludo o un agradecimiento.
- Al reanudar una conversación que terminó en «¡Muchas gracias!», el seguimiento «¿Y si tengo un plan anual?» buscó «¡Muchas gracias! ¿Y si tengo un plan anual?». El fragmento más cercano quedó en 0,329 y el modelo respondió `NO_EVIDENCE`.
- El mismo seguimiento justo después de la pregunta sobre reembolsos encontró el artículo a 0,167 y obtuvo respuesta.

El historial lo hace más frecuente, porque una conversación guardada suele terminar con un agradecimiento. **Aplicado el mismo día como VD-053**, a petición del responsable: la segunda búsqueda une la pregunta nueva a la última pregunta cuyo resultado no fue `CONVERSATION`, y sin ninguna no se hace. Comprobado con Gemini real: pregunta sobre reembolsos, «¡Muchas gracias!» y «¿Y si tengo un plan anual?» dieron `ANSWERED` con el artículo a 0,167 (`historyTurns=2`).
