# VernuDesk — Instrucciones para agentes de desarrollo

> **Propósito:** instrucciones permanentes para cualquier agente de programación que trabaje en este repositorio.  
> **Proyecto:** VernuDesk (nombre provisional; no implica disponibilidad comercial).  
> **Última revisión:** 2026-12-24 · Sprints 0 a 4 completados; Sprint 5 en curso. La existencia de archivos o código debe comprobarse siempre en el repositorio actual.

## 1. Lecturas obligatorias y prioridades

Antes de modificar código (rutas relativas a la raíz `vernudesk/`):

1. [`CURRENT_SPRINT.md`](CURRENT_SPRINT.md): sprint activo, historia siguiente, bloqueos.
2. [`docs/VERNUDESK_CONTEXT.md`](docs/VERNUDESK_CONTEXT.md): producto, usuarios, alcance y estado real.
3. [`docs/VERNUDESK_DECISIONES_TECNICAS.md`](docs/VERNUDESK_DECISIONES_TECNICAS.md): registro oficial de decisiones (VD-001…VD-053) y pendientes (P-1…P-18).
4. [`docs/VERNUDESK_SPRINTS.md`](docs/VERNUDESK_SPRINTS.md): historia y criterios de aceptación aplicables.
5. ADR en [`docs/adr/`](docs/adr/) y, si la tarea toca persistencia, el diseño de datos en [`docs/database/`](docs/database/README.md).

**Orden para resolver discrepancias:** instrucción explícita actual del responsable del proyecto → decisiones confirmadas y ADR vigentes → implementación real del código → documentación vigente → planes y propuestas anteriores. Una decisión marcada **SUSTITUIDA** no se aplica. Si las fuentes se contradicen, **señala el conflicto**; no cambies silenciosamente decisiones ni reescribas grandes áreas sin acordarlo.

No asumas que documentos, rutas, comandos, servicios o funcionalidades existen: **verifícalo**. Distingue siempre entre **aprobado**, **implementado**, **en progreso**, **planificado**, **propuesto** y **descartado**.

## 2. Misión y límites del producto

VernuDesk es un **SaaS B2B multitenant de Helpdesk**, principalmente proyecto de aprendizaje y portafolio.

**MVP aprobado:**

- Identidad global y membresías por organización con roles `OWNER`, `ADMIN`, `AGENT` y `CUSTOMER` (un solo `OWNER` activo por organización); clientes por invitación.
- RBAC con roles y permisos por ámbito `PLATFORM`/`ORGANIZATION`; roles de plataforma sin acceso automático a datos privados.
- Aislamiento multiempresa: recursos, permisos y base de conocimientos separados por organización.
- Tickets creados en portal o desde email, con estados, prioridad, asignación, comentarios públicos/internos y adjuntos.
- Email de entrada **solo para crear tickets**, notificaciones salientes; respuestas en el portal.
- Artículos y PDF con visibilidad interna o compartida con clientes.
- Asistentes RAG para agentes y clientes, con fuentes y recuperación limitada por acceso.
- Dashboard elemental sobre solicitudes; auditoría de acciones relevantes.

**Alcance del diseño de datos:** [`docs/database/`](docs/database/README.md) describe una visión más amplia (equipos, empresas externas, tipos/categorías de ticket, prioridad `URGENT`, visibilidad por equipo, gobierno de datos, etc.). Por VD-039 (P-11 resuelto) rigen VD-003, VD-012 y VD-015: **no implementes** piezas del diseño v1.0 sin una aprobación explícita del responsable para cada una.

**Fuera del MVP salvo aprobación expresa:** microservicios, Kubernetes, Kafka, RabbitMQ, correo bidireccional/hilos, WhatsApp, SLA configurables, roles personalizados, facturación, agentes IA que actúan sobre tickets, automatizaciones complejas o nuevos canales.

La prioridad es **aprendizaje, correctitud, modularidad y seguridad**; no introducir tecnologías o abstracciones únicamente para exhibirlas.

## 3. Arquitectura y tecnologías obligatorias

| Área | Decisión | Estado en el código |
|---|---|---|
| Backend | Java 25 LTS (VD-034) + Spring Boot 4.2.0, **un único monolito modular** | Implementado (base) |
| Modularidad | Spring Modulith 2.2.x; paquete raíz = API pública, `internal` = privado | Implementado; verificación en `ApplicationModulesTests` |
| Módulos | `identity`, `organizations`, `tickets`, `knowledge`, `assistant`, `communications`, `audit`, `governance`, `storage` (VD-024) | Los seis primeros y `storage` creados (`identity` con entidades, autenticación y los contratos públicos `CurrentAccount`, `AccountDirectory`, `AccountRegistration` y `EmailAddresses`; `organizations` con entidades, el contrato de autorización `OrganizationAccess` (`require` y `requireAny`), el contexto RLS para trabajos en segundo plano `BackgroundOrganizationContext` (ADR-0010), la consulta de membresías y nombres `OrganizationMemberships`, `GET /api/organizations[/{id}[/members]]` e invitaciones (`/api/organizations/{id}/invitations`, `/api/invitations/preview` y `/accept`), y el alta de organizaciones por el operador (`/api/platform/organizations`, ADR-0008); `tickets` con las entidades `Ticket` y `TicketComment` y sus repositorios, y la API para crear, listar y ver tickets (`/api/organizations/{id}/tickets[/{ticketId}]`, VD-S2-02; listado paginado y filtrado por `status`, `assignee` y `q`, VD-S2-07) y para asignarlos y cambiar su estado y prioridad (`…/{ticketId}/assignee`, `/status`, `/priority`, VD-S2-03, VD-041), además de los comentarios públicos e internos (`…/{ticketId}/comments`, VD-S2-04, VD-042) y los adjuntos (`…/{ticketId}/attachments`, VD-S2-05); `knowledge` con las entidades `KnowledgeDocument` y `DocumentChunk` y sus repositorios (VD-S3-01) la gestión de la biblioteca para `knowledge:manage` (`/api/organizations/{id}/knowledge/articles`, `/pdfs` y `/documents[/{documentId}[/file]]`, VD-S3-02, VD-045) su lectura por visibilidad y publicación para el personal y los clientes (VD-S3-03) y la indexación en segundo plano (cola `knowledge.indexing_jobs`, extracción con PDFBox y fragmentos; `POST …/documents/{documentId}/indexing`; VD-S3-04, ADR-0010) con un vector por fragmento de Gemini en su nivel gratuito (`ChunkEmbedder`, `knowledge_chunk_embeddings`; sin `GEMINI_API_KEY` la cola espera; VD-S3-05, ADR-0011) y la búsqueda interna `ChunkSearch`, sin HTTP, que solo devuelve fragmentos de documentos publicados y visibles, a la que el asistente llega con el contrato público `KnowledgeSearch` (comprueba la membresía antes de enviar la pregunta a Gemini y devuelve `KnowledgeExcerpt`; VD-S4-02); un cambio de título, texto o archivo borra los fragmentos en la misma transacción y despublicar los conserva (VD-S3-06, VD-048), dependiente de `organizations` y `storage`; `storage` con la interfaz pública `ObjectStorage` en disco (guardar, leer y borrar) y `FileNames`, sin tablas ni dependencias (ADR-0009); `assistant` con el modelo de chat de ADR-0013 (`ChatModelConfiguration`, solo con clave) y `AssistantModel` (VD-S4-02), y el contexto de cada pregunta resuelto en el servidor antes de recuperar (`AssistantContexts`: `assistant:use`, audiencia por permisos, límites en memoria de `AssistantLimits`; VD-S4-03), y las respuestas con fuentes por `POST /api/organizations/{id}/assistant/questions` (`AssistantAnswers` y `AssistantPrompts`: fragmentos autorizados delimitados y escapados como datos no confiables, sin llamar al modelo si no hay ninguno; registro por pregunta sin contenido y métricas `vernudesk.assistant.*` en `AssistantUsage`; VD-S4-04 y VD-S4-05) con umbral de distancia calibrado (`vernudesk.assistant.retrieval.max-distance`, 0,36; VD-S5-09) y las distancias en el registro, señal `NO_EVIDENCE` del modelo y citas verificadas: solo de fragmentos enviados y, sin ninguna válida, sin respuesta (`Citations`, VD-S4-06), y la conversación de ADR-0014 (VD-S5-12): turnos anteriores recortados a 4 y 6.000 caracteres y sin citas (`ConversationHistory`), dos búsquedas en los seguimientos (la segunda con la última pregunta que no fue `CONVERSATION`, VD-053), modelo llamado siempre, respuestas `CHAT:` breves y sin citas como resultado `CONVERSATION` (`ConversationReply`) y `historyTurns` en el registro; y el historial de ADR-0015 (VD-S5-13, VD-052): esquema `assistant` (`ConversationStore`, `Conversations`), la pregunta acepta `conversationId` y devuelve el suyo (el servidor lee los turnos de la base de datos; `history` ya no existe), `GET`/`DELETE …/assistant/conversations[/{conversationId}]`, solo su membresía autora, audiencia guardada, 50 conversaciones y 100 turnos (409), 30 días con purga perezosa provisional (P-18) y fuentes resueltas al abrir con `KnowledgeSearch.passages`; el resto vacíos); `audit` y `governance` sin crear |
| Frontend | **Angular** 22.3.0 + TypeScript, una sola aplicación (VD-014, ADR-0002) | Login, selección de organización y aceptación de invitación (VD-S1-09); Application Shell en `/o/:organizationId` con Home, Members e Invitations (VD-S1-10); tickets con la disposición Page: bandeja o «My requests» con búsqueda, filtros y paginación en la dirección (VD-S2-07), creación y ticket (`tickets`, `tickets/new`, `tickets/:ticketId`, VD-S2-06); biblioteca de conocimiento con la disposición Page: «Knowledge» o «Help articles» con filtros y búsqueda por título, documento con sus ajustes para `knowledge:manage`, nuevo artículo y subida de PDF, y consulta periódica mientras se indexa (`knowledge`, `knowledge/new`, `knowledge/upload`, `knowledge/:documentId`, VD-S3-07); panel del asistente en el segundo canvas del shell con la disposición Evidence, en hilo desde VD-S5-12 (evidencia bajo cada respuesta, plegada en las anteriores; «New conversation»; [`docs/design/assistant-thread/direction-approved.md`](docs/design/assistant-thread/direction-approved.md)) y con el historial de conversaciones guardadas en el mismo panel desde VD-S5-13 (lista que sustituye al hilo, con búsqueda, grupos por día, abrir y borrar una o todas; [`docs/design/assistant-history/direction-approved.md`](docs/design/assistant-history/direction-approved.md)) (`assistant/`: `AssistantPanel`, `AssistantService` y `assistant-rules.ts`; respuesta con un Markdown seguro (párrafos, listas, encabezados, negrita, cursiva y código, sin HTML; VD-S5-11) y citas que seleccionan su pasaje en pestañas, estados sin evidencia, 429 y 503, sin nada en el almacenamiento del navegador; VD-S4-08); proxy `/api` en `proxy.conf.json`. Angular Aria, Angular CDK y Tailwind CSS v4 instalados (VD-044, `VD-S2-08`): menús del shell, barra del cuadro de respuesta y `shared/select.ts`; estilos en `src/styles/` (`theme.css` y `components/`), sin CSS por componente; shell y páginas con carga diferida; interfaz en inglés y español con `@angular/localize` (VD-049, `VD-S4-09`): traducciones en `src/locale/`, selector en el menú de cuenta y en las pantallas de acceso, `npm run i18n:extract` e `i18n:check` |
| Base de datos | PostgreSQL compartido, esquemas por dominio, RLS, UUID v7 (VD-025 a VD-027); pgvector para RAG | PostgreSQL 17 con pgvector 0.8.7 (imagen `pgvector/pgvector:0.8.7-pg17-bookworm`; la extensión `vector` la crea el superusuario en initdb); roles dueño/aplicación, esquemas `identity` y `organizations`, `uuid_generate_v7()` y contexto RLS (`V2`, ADR-0003); `identity.users`, organizaciones, membresías e invitaciones con RLS (`V3`, ADR-0004); credenciales de contraseña (`V4`); catálogo RBAC y matriz de permisos v1 (`V5`, ADR-0006); esquema `tickets` con tickets y comentarios bajo RLS (`V6`) y metadatos de adjuntos (`V7`, ADR-0009; los binarios van al disco, fuera de PostgreSQL); esquema `knowledge` con documentos y fragmentos bajo RLS (`V8`) y la cola de indexación `indexing_jobs`, sin RLS y solo con identificadores, más la generación de indexación (`V9`, ADR-0010); vectores de los fragmentos (768 dimensiones, HNSW por coseno) bajo RLS (`V10`, ADR-0011); esquema `assistant` con conversaciones guardadas y sus turnos bajo RLS (`V11`, ADR-0015) |
| Persistencia | Spring Data JPA / Hibernate (VD-032); Flyway obligatorio para el esquema | Implementado; Hibernate solo valida (`ddl-auto=validate`), `open-in-view` desactivado |
| Autenticación | Sesión de servidor con cookie y CSRF (VD-033, ADR-0005) | Implementado: `/api/auth/csrf`, `/login`, `/me`, `/logout` en `identity.internal` |
| Pruebas | JUnit, Testcontainers, Spring Modulith Test; Vitest en Angular | Implementado |
| Documentación API | springdoc-openapi 3.2.1 + Swagger UI (VD-035), solo con el perfil `local` | Implementado: `/swagger-ui.html`, `/v3/api-docs`; anotar los controladores nuevos |
| Asincronía | Persistencia, reintentos, idempotencia, Transactional Outbox (VD-028) | Indexación de conocimiento (ADR-0010): cola propia en PostgreSQL escrita en la misma transacción, `@Scheduled` con `SKIP LOCKED`, reintentos con espera; desactivada en las pruebas (`vernudesk.knowledge.indexing.scheduler-enabled=false` en `TestDatabase`) |
| IA | Spring AI dentro del backend; sin backend Python. Gemini en el nivel gratuito: embeddings `gemini-embedding-001` (768) y chat `gemini-3.5-flash-lite` con límites propios y registros sin contenido; solo datos de demostración (VD-047, ADR-0011; VD-050, ADR-0013) | Embeddings implementados en `knowledge` (VD-S3-05, solo `EmbeddingModel` de Spring AI 2.1, sin su *starter* ni `PgVectorStore`); chat `gemini-3.5-flash-lite` en `assistant.internal` (VD-S4-02, `spring-ai-google-genai` sin *starter*, construido solo con clave, sin reintentos ni herramientas); solo `knowledge.internal` y `assistant.internal` usan Spring AI o el cliente de Google (`ApplicationModulesTests`) |

**Pendientes que no debes decidir por tu cuenta:** ampliaciones sobre el MVP con piezas del diseño de datos v1.0 (VD-039), cambios en la matriz de permisos v1 (VD-036, ADR-0006), dependencias de los módulos nuevos (P-14), proveedores de IA (VD-047 fija **solo niveles gratuitos** de Google Gemini para embeddings y chat; pasar a un modelo de pago exige una decisión nueva del responsable), correo, almacenamiento y hosting. El proyecto se financia solo: prioriza opciones gratuitas o muy baratas. Si uno bloquea de verdad, pregunta; si no, implementa la mínima solución reversible, etiquétala como provisional y documenta la hipótesis.

### Organización del repositorio

```text
backend/    Spring Boot (Maven Wrapper); módulos en backend/src/main/java/com/vernudesk/<módulo>/
frontend/   Angular (src/app, public/brand, src/styles/brand-tokens.css)
docker/     roles de PostgreSQL y extensión pgvector (initdb, usado por Compose y Testcontainers) y datos de demostración solo locales (postgres/dev-seed: organizaciones `demo` y `harbor` con su biblioteca de artículos; probados por DemoSeedIntegrationTests; mantenerlos al día si cambia el esquema)
docs/       contexto, decisiones, sprints, adr/, database/, arranque local y marca
compose.yaml, .env.example   PostgreSQL local
CURRENT_SPRINT.md, AGENTS.md, README.md
```

## 4. Reglas para el backend Spring Boot

1. Cada módulo posee sus reglas de negocio, entidades, repositorios y su esquema de BD.
2. Entidades JPA, repositorios e implementaciones en `<módulo>/internal/...`; contratos, DTOs mínimos y eventos en el paquete raíz.
3. Nunca importar `otro_modulo.internal.*`; evitar dependencias circulares; declarar `allowedDependencies` en `package-info.java`.
4. Llamada directa a un contrato público para consultas síncronas; eventos internos para efectos secundarios. No abrir APIs HTTP entre módulos.
5. Al crear un módulo nuevo (`audit`, `governance`), actualizar `ApplicationModulesTests` (hoy espera exactamente siete) y documentar sus dependencias.
6. DTOs en los límites HTTP; no exponer entidades JPA. Validación de entrada y errores consistentes, sin trazas internas.
7. Ejecutar `ApplicationModules.verify()` en cada cambio que toque módulos.

## 5. Reglas para el frontend Angular

- **Una sola aplicación Angular** para clientes, agentes, administradores y propietarios; áreas por rol con el Router. No crear varias aplicaciones desplegables.
- **Application Shell (VD-031):** alternativa visual D, sidebar colapsable, navegación adaptada al rol en la organización activa y asistente IA como panel lateral bajo demanda. No cambiar estas decisiones sin aprobación. La alternativa D está descrita en [`docs/design/shell/direction-approved.md`](docs/design/shell/direction-approved.md) (P-17 resuelto), con el prototipo `docs/design/shell/dir-2-canvas.html` como referencia visual.
- Sugerencias, no obligaciones: componentes *standalone*, `HttpClient` con tipos, formularios reactivos, TypeScript estricto, carpetas por funcionalidad (`auth`, `organizations`, `tickets`, `knowledge`, `assistant`, `shared`).
- Los *guards* y la adaptación por rol solo mejoran la navegación; **no** sustituyen la autorización en Spring Boot. No confiar en `organizationId`, roles o recursos enviados por el navegador.
- Autenticación (VD-033, ADR-0005): sesión con cookie; Angular usa el soporte XSRF de `HttpClient` (cookie `XSRF-TOKEN`, cabecera `X-XSRF-TOKEN`) y llama a la API desde el mismo origen mediante el proxy de desarrollo. No guardar tokens ni datos de sesión en `localStorage`.
- **Cada vista nueva** (página o pantalla) se diseña con la *skill* `ui-ux-pro-max` y después se le añaden animaciones y transiciones con las *skills* de Emil Kowalski (`emilkowalski/skills`): `animate` para crearlas, con el criterio de `emil-design-eng`, y `animation-performance` si hay riesgo de perder fotogramas. Están en `~/.agents/skills/`; si la herramienta no las ofrece, leer su `SKILL.md` directamente. La paleta y la tipografía genéricas de `ui-ux-pro-max` no sustituyen la marca ni la alternativa D: de ella se aplican las reglas de UX (estados vacíos, carga, errores, accesibilidad). Las animaciones respetan `prefers-reduced-motion`, animan preferentemente `transform` y `opacity` y solo existen si aportan algo (orientar, confirmar, dar continuidad). Al terminar la vista, auditarla con la *skill* `web-design-guidelines` y corregir los hallazgos antes de darla por hecha; si alguno no se corrige (por contradecir la marca, la alternativa D o una decisión vigente), indicarlo en la entrega con el motivo.
- **Idiomas (VD-049, [ADR-0012](docs/adr/0012-idiomas-de-la-interfaz.md)):** interfaz en inglés (idioma de origen, el del código) y español con `@angular/localize`; las traducciones se cargan antes de arrancar y cambiar de idioma recarga la página. Todo texto nuevo de la interfaz (plantillas con `i18n`, TypeScript con `$localize`) se marca y se traduce en `frontend/src/locale/messages.es.json` en la misma historia. No se traducen el contenido de las personas ni los mensajes del backend.
- **Librerías de interfaz (VD-044):** componentes propios; el comportamiento accesible (pestañas, menús, listas, *combobox*, diálogos) con Angular Aria (`@angular/aria`) y Angular CDK, y los estilos con Tailwind CSS v4, cuyo `@theme` apunta a los tokens de [`frontend/src/styles/brand-tokens.css`](frontend/src/styles/brand-tokens.css) (ver [`docs/BRAND_GUIDELINES.md`](docs/BRAND_GUIDELINES.md)). No añadir librerías de componentes con estilos (Angular Material, PrimeNG…), *plugins* o kits de Tailwind, librerías de estado ni generadores sin una decisión nueva. Desde `VD-S2-08` no hay CSS por componente (`styles`, `styleUrl`): la maquetación de una vista va en utilidades dentro de su plantilla, y una pieza que se repite en varias vistas es una clase `vd-*` de la capa `components` escrita con `@apply` en `frontend/src/styles/components/`. Las utilidades solo usan los alias de `theme.css`; un valor arbitrario (`[...]`) se justifica cuando reproduce una medida que el diseño ya tiene y ningún token cubre.

## 6. Reglas de PostgreSQL, multitenancy y RLS

- **Esquemas por dominio** (`identity`, `organizations`, `tickets`, …). No usar `authorization` como nombre de esquema (palabra reservada). El catálogo RBAC vive en `organizations` (VD-036): tablas globales sin RLS y de solo lectura para el rol de aplicación; la matriz solo cambia con una migración nueva y actualizando `RbacCatalogIntegrationTests` y ADR-0006.
- Toda tabla propiedad de una organización lleva `organization_id UUID NOT NULL`, `UNIQUE (organization_id, id)` cuando otras tablas la referencien, y claves foráneas compuestas `(organization_id, parent_id)` para impedir relaciones entre organizaciones.
- Toda tabla empresarial nueva tiene **RLS** (`ENABLE` y `FORCE ROW LEVEL SECURITY`) con una política `USING (organization_id = public.current_organization_id()) WITH CHECK (organization_id = public.current_organization_id())`. Sin contexto, no devuelve filas.
- Fijar el contexto **por transacción** y solo tras validar membresía en el backend, mediante `organizations.internal.OrganizationDatabaseContext` (ejecuta `set_config('app.current_organization_id', id, true)` y exige transacción activa). Nunca `SET` de sesión con conexiones del pool. No exponer ese componente fuera del módulo `organizations`. **Únicas excepciones:** (1) [ADR-0007](docs/adr/0007-aceptacion-de-invitaciones-y-contexto-rls.md): la vista previa y la aceptación de invitaciones fijan el contexto antes de que exista la membresía, solo para buscar por organización **y** hash del token (`InvitationAcceptance.findUsable`); (2) [ADR-0008](docs/adr/0008-alta-de-organizaciones-por-el-operador.md): el operador de plataforma, tras comprobar su permiso `tenants:*` con `PlatformAccess`, fija el contexto solo para crear la organización y emitir o revocar su primera invitación (`PlatformOrganizations`); (3) [ADR-0010](docs/adr/0010-indexacion-asincrona-de-documentos.md): los trabajos en segundo plano fijan, con `organizations.BackgroundOrganizationContext`, el contexto de una organización activa leída de una fila que escribió el propio backend (la cola `knowledge.indexing_jobs`, única tabla empresarial sin RLS y solo con identificadores), nunca de una petición; ningún controlador puede depender de él (`ApplicationModulesTests`). Cualquier otro caso requiere un ADR nuevo.
- Contexto de usuario ([ADR-0004](docs/adr/0004-modelo-de-identidad-y-organizaciones.md)): `app.current_user_id`, leído por `public.current_user_id()`, solo habilita **lecturas** de las membresías propias y de las organizaciones con membresía activa. Fijarlo por transacción y únicamente con la identidad autenticada, mediante `organizations.internal.UserDatabaseContext` (toma la cuenta de `identity.CurrentAccount`, nunca de la petición); nunca permite escribir.
- Roles ([ADR-0003](docs/adr/0003-roles-de-base-de-datos-y-rls.md)): el backend se conecta como `DB_APP_USER` (sin `SUPERUSER`, `BYPASSRLS` ni permiso para crear objetos); Flyway migra como `DB_OWNER_USER`; el superusuario solo inicializa el volumen. No crear workers con `BYPASSRLS` por comodidad.
- Cada migración que cree un esquema debe conceder `USAGE` y los permisos por defecto `SELECT, INSERT, UPDATE, DELETE` a `${app-role}`, como `V2__database_foundation.sql`. No conceder `TRUNCATE` (RLS no lo filtra).
- RLS es defensa en profundidad: **no** sustituye el filtrado por organización en las consultas ni RBAC.
- Claves principales UUID v7 (VD-027) con `DEFAULT public.uuid_generate_v7()` (provisional hasta disponer de `uuidv7()` nativo; P-15). Si la aplicación genera el identificador, también debe ser UUID v7.
- `TIMESTAMPTZ` para instantes; `JSONB` solo para metadatos/configuración; estados como `VARCHAR` + `CHECK` o catálogo.
- Crear **solo** las tablas que necesita la historia en curso; el catálogo de 99 tablas de `docs/database/` es una visión, no un requisito.

## 7. Migraciones de base de datos

- Flyway con SQL en `backend/src/main/resources/db/migration/`. Las nuevas migraciones continúan desde **`V12__descripcion.sql`** (existen `V1` a `V11`); no usar `V001__…` (choca con `V1__bootstrap.sql`).
- Migraciones inmutables una vez aplicadas en entornos compartidos; corregir con una migración nueva.
- Seeds de catálogos estables (roles, permisos) mediante migraciones versionadas e idempotentes.
- Nunca `ddl-auto=update`; Hibernate como mucho valida el esquema.
- Probar cada migración desde BD vacía con Testcontainers; incluir pruebas de restricciones y de RLS con el rol de aplicación.
- Cambios incompatibles con expand–migrate–contract ([`docs/database/MIGRATION_STRATEGY.md`](docs/database/MIGRATION_STRATEGY.md)).

## 8. Seguridad: requisitos no negociables

- Autenticar y autorizar **en el backend** cada operación sobre recursos empresariales.
- Validar membresía activa, rol y permiso en la **organización solicitada**; no confiar en un ID aportado por el frontend. Toda operación sobre datos de una organización empieza con `organizations.OrganizationAccess.require(organizationId, OrganizationPermission)` dentro de una transacción (VD-S1-07, ADR-0006): responde `404` si la cuenta no es miembro activo de una organización activa, `403` si falta el permiso, y fija el contexto RLS solo si autoriza.
- Filtrar por organización **y recurso autorizado** en lecturas, escrituras, descargas y consultas.
- Una cuenta puede ser `OWNER` en una empresa, `AGENT` en otra y `CUSTOMER` en una tercera; no trasladar permisos. Los roles de plataforma no conceden acceso a datos de organizaciones.
- Los clientes acceden solo a sus propios tickets y comentarios públicos; nunca a notas internas.
- Verificar que el agente asignado pertenece a la organización del ticket.
- No exponer archivos mediante rutas directas sin verificar acceso.
- RAG: restringir recuperación por `organization_id` y visibilidad **antes** de construir el contexto del modelo.
- Tratar PDFs, correos y contenido recuperado como entrada no confiable (tipo/tamaño, inyección de instrucciones, exfiltración).
- Auditar acciones relevantes (VD-029) sin registrar contraseñas, tokens, secretos ni datos sensibles. Nunca subir secretos reales al repositorio (`.env` está ignorado; solo `.env.example`).
- Webhooks de correo: verificar autenticidad, pertenencia a organización e idempotencia.

Si una petición pone en peligro el aislamiento multiempresa, **no la implementes de forma insegura**. Explica el riesgo y ofrece el cambio mínimo seguro.

## 9. Pruebas automatizadas

- Backend: `cd backend && .\mvnw.cmd test` (Windows) o `./mvnw test`. Requiere Docker en marcha (Testcontainers) y ejecutarse desde `backend/`.
- Las pruebas con base de datos usan `com.vernudesk.TestDatabase` (contenedor compartido con la imagen de Compose, inicializado con los scripts reales de roles y de pgvector; datasource como rol de aplicación y Flyway como dueño). Registrar sus propiedades con `@DynamicPropertySource`; no usar `@ServiceConnection`, que conectaría como superusuario. Las pruebas nunca llaman a Gemini ni necesitan clave: las que ejecutan el indexador importan `FakeEmbeddingModel.Configuration` (modelo determinista sin red), y `TestDatabase` deja vacías las claves de embeddings y de chat. Las pruebas de otros módulos que necesitan documentos indexados de verdad usan `knowledge.internal.KnowledgeIndexingForTests` (solo en pruebas: ejecuta la cola y crea PDF reales), con un modelo de embeddings determinista propio, como `AssistantAnswersIntegrationTests.FakeModels`.
- Frontend: `cd frontend && npm run build` y `npm test -- --watch=false`.
- Reglas de negocio con pruebas unitarias; accesos multiempresa y permisos con **pruebas negativas** (usuarios y organizaciones ajenos).
- RLS probado con el rol de aplicación: otra organización, contexto ausente y contexto que no se filtra a otra transacción.
- No afirmes que algo está probado si no ejecutaste la comprobación; si no puede ejecutarse, informa el motivo exacto y cómo ejecutarla.

## 10. Convenciones de implementación

- Código, clases, paquetes y API en **inglés**; documentación de producto y explicaciones al responsable en **español**.
- Paquetes `com.vernudesk.<módulo>`; tablas y columnas en `snake_case` dentro del esquema de su módulo; códigos de rol y permiso en mayúsculas (`OWNER`) y `resource:action`.
- Primero la solución directa y segura; abstraer al aparecer un segundo caso real.
- Configuración por variables de entorno para secretos y direcciones; documentar solo valores de desarrollo **no sensibles**.
- No introducir librerías, servicios externos, patrones o capas sin necesidad concreta. No cambiar de framework ni convertir el proyecto en microservicios.

## 11. Forma de trabajar por tarea

1. **Inspecciona el estado real:** archivos, Git, tests, configuración y migraciones. No sobrescribas trabajo ajeno.
2. **Define el objetivo:** cita la historia del sprint y sus criterios de aceptación.
3. **Propón un plan pequeño:** archivos a cambiar y decisiones necesarias; evita refactors no relacionados.
4. **Implementa por cortes verticales** verificables.
5. **Prueba lo cambiado** (unidades, integración, multiempresa, RLS y arquitectura según corresponda).
6. **Documenta lo necesario** (sección 12).
7. **Entrega un resumen reproducible** (sección 14).

## 12. Documentación obligatoria y actualización de decisiones y sprints

- **Al terminar una sesión:** actualizar en `CURRENT_SPRINT.md` el estado de las historias (solo con evidencia), el registro (fecha, trabajo, verificación real, siguiente acción), los bloqueos y la siguiente acción única.
- **Al cambiar una decisión:** añadir una entrada nueva en `docs/VERNUDESK_DECISIONES_TECNICAS.md` con el siguiente identificador libre `VD-NNN` (fecha, contexto, decisión, justificación, consecuencias) y marcar la anterior como **SUSTITUIDA** sin borrar su texto. Nunca convertir una recomendación o propuesta en decisión sin la aprobación del responsable.
- **Decisiones de alcance arquitectónico** (seguridad, persistencia, módulos, autenticación, proveedores): crear un ADR en `docs/adr/NNNN-titulo.md` usando la plantilla del registro de decisiones.
- **Al cambiar la planificación:** actualizar `docs/VERNUDESK_SPRINTS.md` y mantener `CURRENT_SPRINT.md` sincronizado. No modificar el alcance de sprints cerrados; al cerrar un sprint, registrar el cierre (plantilla de la sección 7 de los sprints) y crear el nuevo `CURRENT_SPRINT.md`.
- **Al cambiar comandos, variables o arranque:** actualizar `README.md` y `docs/ARRANQUE_LOCAL.md`.
- **Al cambiar persistencia:** documentar la migración y, si se desvía del diseño de `docs/database/`, explicar por qué.

## 13. Definition of Done por historia

- [ ] El caso de uso funciona y cumple los criterios de aceptación.
- [ ] Compila y las pruebas pertinentes pasan, con comandos y resultados reportados.
- [ ] Nuevas reglas de negocio con pruebas unitarias relevantes.
- [ ] Acceso multiempresa y permisos con pruebas negativas.
- [ ] Persistencia: migración Flyway versionada, RLS en tablas empresariales y prueba desde BD vacía.
- [ ] Los cambios entre módulos respetan interfaces y la verificación de Spring Modulith.
- [ ] Si cambió Angular: rutas, build y pruebas verificadas; autorización sensible comprobada en el backend.
- [ ] Contratos HTTP, errores y validaciones documentados cuando cambian.
- [ ] Sin secretos añadidos ni alcance ampliado.

## 14. Contrato de entrega para el agente

Al finalizar cada tarea, responde con este formato breve:

1. **Objetivo / historia:** qué se buscaba completar.
2. **Cambios realizados:** módulos y archivos principales.
3. **Verificación:** comandos y resultado (`PASÓ`, `FALLÓ` o `NO EJECUTADO`), sin inventar pruebas.
4. **Decisiones / advertencias:** supuestos, seguridad y ADR actualizado si corresponde.
5. **Siguiente paso:** una acción concreta del sprint vigente.

Si solo estás diseñando, separa expresamente **propuesta** de **implementación** y no marques historias completadas.

## 15. Ruta del proyecto

| Sprint | Contenido | Estado |
|---|---|---|
| 0 | Proyecto Spring, modularidad, PostgreSQL, Flyway, tests, arranque | Completado (2026-12-01) |
| 1 | Fundación de BD con RLS, identidad, organizaciones, RBAC, invitaciones, autorización, UI mínima y shell | Completado (2026-12-18) |
| 2 | Tickets, comentarios, asignación y adjuntos | Completado (2026-12-22) |
| 3 | Artículos, PDF, permisos e indexación | Completado (2026-12-23) |
| 4 | RAG de agentes/clientes y fuentes | Completado (2026-12-23) |
| 5 | Entrada de email, notificaciones y dashboard mínimo | En curso |
| 6 | Endurecimiento, pruebas integrales, despliegue y demo | Planificado |

No adelantar integraciones de sprints futuros sin una dependencia real. Los sprints son un plan adaptable, no autorización para implementar todo de una vez. La siguiente acción concreta está siempre en `CURRENT_SPRINT.md`.
