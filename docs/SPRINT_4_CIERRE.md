# VernuDesk — Cierre del Sprint 4

> **Sprint:** 4 — Asistentes IA con RAG autorizado
> **Estado:** COMPLETADO (2026-12-23) — las nueve historias completadas y los cinco criterios de aceptación con evidencia en pruebas; el panel se validó con el backend y Gemini reales. La demo «desde otra organización, sin fuga» queda sin hacer con datos reales (la demo local tiene una sola organización)
> **Ubicación:** `docs/SPRINT_4_CIERRE.md` (antes `CURRENT_SPRINT.md`); el sprint operativo continúa en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md)
> **Última actualización:** 2026-12-23
> **Sprint anterior:** [Cierre del Sprint 3](SPRINT_3_CIERRE.md) · [Cierre del Sprint 2](SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](VERNUDESK_SPRINTS.md#sprint-4--asistentes-ia-con-rag-autorizado) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** responder preguntas con el conocimiento que cada usuario puede leer, citando las fuentes y sin acciones autónomas.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Proveedor (VD-047, [ADR-0011](adr/0011-embeddings-modelos-de-ia-y-pgvector.md)):** solo niveles gratuitos de Google Gemini, sin cuenta de facturación y con datos de demostración. Los embeddings `gemini-embedding-001` (768) ya están implementados en `knowledge`. El chat usará un modelo Gemini Flash gratuito, con la misma `GEMINI_API_KEY`. Pasar a un modelo de pago exige una decisión nueva del responsable.
- **Qué queda de `VD-S4-01`:** el proveedor ya está elegido. Falta fijar el modelo Flash concreto según lo que ofrezca entonces el nivel gratuito, los límites de consumo por organización y qué se registra de cada pregunta. Se documenta como nota de ADR-0011 o, si cambia algo de lo decidido, con una decisión nueva.
- **Módulo `assistant`:** puede depender de `organizations` y `knowledge`. Desde `VD-S4-02` tiene el modelo de chat (`ChatModelConfiguration`, solo con clave) y `AssistantModel`, desde `VD-S4-03` resuelve el contexto de cada pregunta en el servidor (`AssistantContexts`, con los límites de `AssistantLimits`) desde `VD-S4-04`/`VD-S4-05` responde por HTTP con sus fuentes (`AssistantAnswers`, `AssistantPrompts`, `AssistantUsage`) y desde `VD-S4-06` descarta fragmentos lejanos y solo presenta respuestas con citas verificadas (`Citations`). Recupera con el contrato público `knowledge.KnowledgeSearch`: comprueba la membresía, calcula el vector de la pregunta y busca con `ChunkSearch`, que es interno y solo devuelve fragmentos de documentos publicados y visibles.
- **Permisos (matriz v1, ADR-0006):** `assistant:use` lo tienen los cuatro roles. La recuperación aplica además `knowledge:read_internal` o `knowledge:read_shared`: el cliente solo recupera documentos `SHARED_WITH_CUSTOMERS` y el personal también los `INTERNAL`. Toda pregunta empieza con `OrganizationAccess.require(…)`.
- **Contexto del servidor (AGENTS.md §8):** organización, identidad y rol se resuelven en el backend. El filtro por organización, visibilidad y publicación se aplica **antes** de construir el contexto del modelo. Nunca se confía en lo que envíe el navegador.
- **Conversaciones (VD-039):** el MVP no exige guardar conversaciones completas. Persistirlas, versionar los *prompts* o guardar trazas del diseño de datos v1.0 necesita una aprobación expresa.
- **Sin acciones:** la IA no cierra, asigna ni cambia tickets, ni ejecuta operaciones de negocio. Solo responde.
- **Entrada no confiable:** el texto de los PDF y artículos recuperados puede intentar inyectar instrucciones o pedir datos. Va delimitado como contexto, nunca como instrucciones, y las citas solo pueden apuntar a fragmentos realmente recuperados.
- **Idiomas (VD-049, [ADR-0012](adr/0012-idiomas-de-la-interfaz.md)):** interfaz en inglés y español con `@angular/localize`; todo texto nuevo, incluido el panel del asistente, se marca y se traduce en la misma historia.
- **Interfaz (VD-031, VD-044):** el asistente es el panel lateral bajo demanda del shell. Cada vista nueva pasa por `ui-ux-pro-max`, las animaciones de Emil Kowalski y la auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir.

## 2. Backlog del Sprint 4

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S4-01` | P0 | DOC | Modelo de chat Flash gratuito, límites de consumo y datos registrados | VD-047 ✔ (proveedor); comprobación real de Gemini ✔ | Completado: VD-050, [ADR-0013](adr/0013-modelo-de-chat-limites-y-registros-del-asistente.md) |
| `VD-S4-02` | P0 | BE | Spring AI dentro de `assistant` mediante contratos públicos de `knowledge` y `organizations` | VD-S4-01 ✔ | Completado (evidencias en la sección 9) |
| `VD-S4-03` | P0 | BE | Contexto (organización, identidad y rol) resuelto en el servidor antes de recuperar | VD-S4-02 ✔ | Completado (evidencias en la sección 10) |
| `VD-S4-04` | P0 | BE | Respuestas a clientes solo con documentos `SHARED_WITH_CUSTOMERS` de su organización | VD-S4-03 ✔ | Completado (evidencias en la sección 11) |
| `VD-S4-05` | P0 | BE | Respuestas al personal con documentos compartidos e internos de su organización | VD-S4-03 ✔ | Completado (evidencias en la sección 11) |
| `VD-S4-06` | P0 | BE | Referencias verificables y aviso de falta de evidencia cuando el contexto no basta | VD-S4-04 ✔, VD-S4-05 ✔ | Completado (evidencias en la sección 12) |
| `VD-S4-07` | P0 | BE | Pruebas de fuga entre organizaciones, acceso interno e inyección de instrucciones en PDF | VD-S4-04 a VD-S4-06 ✔ | Completado (evidencias e inventario en la sección 13) |
| `VD-S4-09` | P1 | FE | Interfaz en inglés y español: textos marcados y traducidos, selector de idioma y formatos por idioma (VD-049, [ADR-0012](adr/0012-idiomas-de-la-interfaz.md)); antes de `VD-S4-08` | VD-049 ✔ | Completado (evidencias en la sección 8) |
| `VD-S4-08` | P1 | FE | Panel del asistente en Angular para clientes y personal; métricas de coste y latencia sin contenido sensible | VD-S4-06 ✔ | Completado: validado con el backend y Gemini reales (evidencias en la sección 14) |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| Comprobación real de los embeddings (pasa del Sprint 3) | VD-S4-01 en adelante | **Cerrado el 2026-12-23** (registro). La demo se indexó con `gemini-embedding-001` y 768 dimensiones |
| Límites del nivel gratuito de Gemini | VD-S4-01, VD-S4-08 | Google no publica las cifras de los modelos Flash y la API no las devuelve. Tope global provisional de 10 por minuto y 400 por día hasta leer el panel de AI Studio del proyecto (VD-050); el nivel gratuito puede cambiar |
| P-16 — auditoría | Preguntas al asistente y acciones sobre documentos | Abierto; sin módulo `audit` |
| Datos de demostración con una sola organización | Demo «consulta desde otra empresa sin fuga» | Crear una segunda organización con el operador (ADR-0008) o ampliar `dev-seed`, solo en local |

## 4. Criterios de aceptación del sprint

- [x] La pregunta de un cliente no recupera documentos internos de su organización. *(Pruebas automatizadas, sección 13; comprobado con Gemini real el 2026-12-23, sección 14.)*
- [x] Ningún rol recupera documentos de otra organización. *(Pruebas automatizadas, sección 13; demo real pendiente: la demo local tiene una sola organización.)*
- [x] Las citas corresponden a fragmentos realmente recuperados y autorizados. *(Pruebas automatizadas, secciones 12 y 13.)*
- [x] Sin contexto suficiente, el asistente no inventa una resolución. *(Pruebas automatizadas con modelo falso, sección 12; con Gemini real, una pregunta sin relación no llega al modelo, sección 14. Falta ver una respuesta `NO_EVIDENCE` del propio modelo.)*
- [x] La IA no cierra ni asigna tickets ni ejecuta operaciones de negocio. *(Modelo sin herramientas y regla de arquitectura, sección 13.)*

**Demo:** la misma pregunta con una cuenta de cliente y otra de agente, con fuentes distintas; y una pregunta desde otra organización, sin fuga.
**Riesgo a vigilar:** recuperación insegura, alucinaciones y límites del nivel gratuito.

## 5. Definition of Done

- [x] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo. *(Backend: 388 pruebas; frontend: 263 pruebas en 31 archivos; evidencias por historia en esta página.)*
- [x] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos). *(`KnowledgeSearchIntegrationTests`, `AssistantContextsIntegrationTests`, `AssistantAnswersIntegrationTests`, `AssistantSecurityIntegrationTests`, `AssistantLimitsTests`, `CitationsTests`; inventario en la sección 13.)*
- [x] Si hay persistencia nueva: migraciones Flyway versionadas (desde `V11`), probadas desde BD vacía; RLS probado con el rol de aplicación. *(No aplica: el sprint no añadió tablas ni migraciones; las conversaciones no se guardan (VD-039) y los límites viven en memoria (ADR-0013).)*
- [x] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro. *(Siete módulos; `assistant` depende solo de las API públicas de `organizations` y `knowledge`; reglas `onlyTheKnowledgeAndAssistantInternalsUseTheAiProvider` y `theAssistantCannotActOnTicketsOrSendMessages`.)*
- [x] Las pruebas nunca llaman a Gemini ni necesitan clave (modelos deterministas, como `FakeEmbeddingModel`). *(`TestDatabase` deja vacías las claves de embeddings y de chat; las llamadas reales solo se hicieron a mano, fuera de las pruebas.)*
- [x] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real. *(Última ejecución el 2026-12-23, al cerrar el sprint: build correcto y 263 pruebas, 0 fallos; `npm run i18n:check` completo.)*
- [x] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio. *(OpenAPI en `AssistantController`; contrato en la sección 11 y su cambio en la 12; ADR-0012 y ADR-0013, VD-049 y VD-050; `GEMINI_API_KEY` solo en `.env`, ignorado, y vacía en `.env.example`.)*

## 6. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-23 | Sprint 3 cerrado ([SPRINT_3_CIERRE.md](SPRINT_3_CIERRE.md)) sin la comprobación real de Gemini, que pasa a este sprint. Sprint 4 iniciado con el backlog del plan; el proveedor de `VD-S4-01` ya está decidido por VD-047 | Solo documentación | Comprobar los embeddings con una clave real |
| 2026-12-23 | Propuesta de [ADR-0012](adr/0012-idiomas-de-la-interfaz.md), interfaz en inglés y español (sería VD-049 y la historia `VD-S4-09`), a petición del responsable; sin implementar | Solo documentación; documentación oficial de Angular 22.3.4 consultada | Respuestas del responsable a ADR-0012 |
| 2026-12-23 | ADR-0012 aceptado con todas las opciones recomendadas (VD-049); historia `VD-S4-09` añadida al Sprint 4 antes de `VD-S4-08` | Solo documentación | VD-S4-09 |
| 2026-12-23 | VD-S4-09: `@angular/localize` 22.3.0 con traducciones al arrancar; 455 mensajes marcados y traducidos (`src/locale/`); selector de idioma en el menú de cuenta y en las pantallas de acceso; fechas y números `es-CO`; errores del backend e indexación según el idioma; `npm run i18n:extract` e `i18n:check` | `npm run i18n:check`, `npm run build` y `npm test -- --watch=false` (243 pruebas, 0 fallos); `i18n:check` falla al quitar una traducción; recorrido real en español con propietario, agente y cliente (escritorio, 900 px y móvil) sin textos en inglés ni errores de consola | Comprobar los embeddings con una clave real |
| 2026-12-23 | Comprobación real de Gemini: `GEMINI_API_KEY` en `.env` (proyecto sin facturación) y backend reiniciado; el artículo de la demo pasó a `INDEXED` dos segundos después del arranque, con 1 fragmento y 1 vector | Consulta de solo lectura en PostgreSQL: modelo `gemini-embedding-001`, 768 dimensiones, 768 valores distintos de cero, norma 0,584 (a 768 dimensiones Gemini no normaliza; la distancia coseno no se ve afectada), cola vacía y sin errores | Proponer `VD-S4-01` |
| 2026-12-23 | Propuesta de [ADR-0013](adr/0013-modelo-de-chat-limites-y-registros-del-asistente.md) para `VD-S4-01` (sería VD-050): `gemini-3.5-flash-lite` configurable, una pregunta por respuesta, límites propios en memoria y registros sin contenido; sin implementar | Solo documentación; páginas oficiales de Google AI Studio (precios, límites, modelos y retiradas) y de Spring AI 2.1.1 consultadas | Respuestas del responsable a ADR-0013 |
| 2026-12-23 | ADR-0013 aceptado con todas las opciones recomendadas (VD-050): `gemini-3.5-flash-lite`. Prueba de una línea con la clave real | `gemini-3.5-flash-lite`: HTTP 200 en 2,4 s y, con razonamiento `MINIMAL` y `temperature` 0,2, en 0,9 s. `gemini-3.8-flash`: sin respuesta en 60 s, 400 con `MINIMAL` y 503 por alta demanda con `LOW` | `VD-S4-02` |
| 2026-12-23 | VD-S4-02: contrato público `knowledge.KnowledgeSearch` (membresía antes de enviar la pregunta, vector `RETRIEVAL_QUERY`, búsqueda filtrada) y modelo de chat de `assistant` (`spring-ai-google-genai`, solo con clave, sin reintentos ni herramientas); regla de arquitectura nueva | `./mvnw test`: 344 pruebas, 0 fallos (15 nuevas). Comprobación real fuera de las pruebas: vector de pregunta de 768 dimensiones y distancia menor para la pregunta relacionada | `VD-S4-03` |
| 2026-12-23 | VD-S4-03: `AssistantContexts` resuelve en el servidor organización, cuenta, rol y audiencia antes de recuperar (pregunta de 1 a 1.000 caracteres, `assistant:use`, modelos configurados, límites y `KnowledgeSearch` con 5 fragmentos); `AssistantLimits` con los límites de ADR-0013 en memoria y días de medianoche a medianoche del Pacífico | `./mvnw test`: 359 pruebas, 0 fallos (15 nuevas) | `VD-S4-04` y `VD-S4-05`, juntas |
| 2026-12-23 | VD-S4-04 y VD-S4-05: `POST /api/organizations/{organizationId}/assistant/questions` con respuesta y fuentes; *prompt* con los fragmentos autorizados numerados, delimitados y escapados como datos no confiables; sin fragmentos, `NO_EVIDENCE` sin llamar al modelo; errores 400, 429 con `Retry-After` y 503; registro por pregunta sin contenido y métricas `vernudesk.assistant.*` | `./mvnw test`: 373 pruebas, 0 fallos (14 nuevas). Docker Desktop arrancado para Testcontainers | `VD-S4-06` |
| 2026-12-23 | VD-S4-06: umbral de distancia provisional (0,40, configurable); señal `NO_EVIDENCE` del modelo; citas verificadas (se quitan las de fragmentos no enviados; sin ninguna válida, `NO_EVIDENCE`); fuentes = solo las citadas (sale el campo `cited`); registro con `retrieved`, `removedCitations` y `reason` | `./mvnw test`: 382 pruebas, 0 fallos (10 nuevas, 1 sustituida) | `VD-S4-07` |
| 2026-12-23 | VD-S4-07: `AssistantSecurityIntegrationTests` de extremo a extremo (PDF real indexado con inyección, modelo que obedece la inyección, pregunta que pide documentos internos, cambios de visibilidad y publicación, acceso perdido); regla `theAssistantCannotActOnTicketsOrSendMessages`; puente de pruebas `KnowledgeIndexingForTests`; inventario de amenazas | `./mvnw test`: 388 pruebas, 0 fallos (6 nuevas). Mutación: sin el escape del *prompt* fallan 2 de las 5 pruebas nuevas | `VD-S4-08` |
| 2026-12-23 | VD-S4-08: tres disposiciones clicables del panel ([`docs/design/assistant/`](design/assistant/index.html)); el responsable eligió **Evidence** ([direction-approved.md](design/assistant/direction-approved.md)). `AssistantPanel` en el segundo canvas del shell con `AssistantService` (`POST …/assistant/questions` con el idioma de la interfaz): respuesta con citas que seleccionan su pasaje en pestañas de Angular Aria, enlaces a los documentos, estados sin evidencia, límite por tipo con la hora de `retryAt`, no disponible con «Try again», 403, 404 y 400; menú de preguntas anteriores; 62 mensajes nuevos traducidos | `npm run build`; `npm test -- --watch=false`: 261 pruebas, 0 fallos (18 nuevas); `npm run i18n:check` completo; recorrido en Chrome sin interfaz contra una API simulada (escritorio y móvil, claro y oscuro, inglés y español); auditoría `web-design-guidelines` con 6 correcciones. Sin backend ni Gemini reales | Validar con el backend y Gemini reales |
| 2026-12-23 | VD-S4-08 validada con el backend y Gemini reales: dos artículos de demostración creados por la API (interno «Credenciales filtradas: procedimiento interno» y compartido «Facturación y facturas»), indexados con `gemini-embedding-001`; recorrido en español con propietario y cliente. Corregido: el panel muestra como listas las viñetas Markdown que escribe Gemini (`answerBlocks`) | 8 preguntas: el personal recibe la respuesta del documento interno y el cliente `NO_EVIDENCE` (recupera 2 documentos frente a 3); facturación respondida a los dos con su fuente; pregunta sin relación sin llamar al modelo; «Abrir artículo» abre el documento. `npm test -- --watch=false`: 263 pruebas, 0 fallos; `npm run build` e `i18n:check` correctos | Cerrar el Sprint 4 |
| 2026-12-23 | Cierre del Sprint 4: las nueve historias completadas; cierre en la sección 15 y Sprint 5 iniciado en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md) | `cd backend && ./mvnw test`: 388 pruebas, 0 fallos. `cd frontend && npm test -- --watch=false`: 263 pruebas, 0 fallos; `npm run build` correcto | Sprint 5: `VD-S5-01` |

## 7. Siguiente acción

Sprint cerrado el 2026-12-23: cierre en la sección 15. El Sprint 5 continúa en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).

## 8. Evidencias de VD-S4-09

**Mecanismo (ADR-0012):** `@angular/localize` 22.3.0 (la 22.3.4 exige el compilador 22.3.4), traducciones en tiempo de ejecución. `main.ts` elige el idioma y carga `i18n/messages.es.json` antes de importar la aplicación (`bootstrap.ts`); si el archivo falla, arranca en inglés. Cambiar de idioma guarda `vd-language` en el navegador y recarga la página.

**Implementación (`frontend/`):**
- `src/app/i18n/`: `language.ts` (preferencia guardada, si no el idioma del navegador, si no inglés; `LOCALE_ID` `en-US` o `es-CO`), `LanguageService` y el selector `vd-language-switch` de las pantallas de acceso. En el shell, bloque «Language» del menú de cuenta, que pasa a llamarse «Account, theme and language».
- Todas las vistas marcadas con `i18n` y `$localize`: 455 mensajes en `src/locale/messages.json` (generado) y su traducción en `messages.es.json`, en español neutro y con tuteo. Los nombres de los idiomas no se traducen.
- Formatos: `DatePipe` y `DecimalPipe` con el `LOCALE_ID`; `relativeTime` y `fileSize` con `Intl` en el idioma activo; el patrón corto de fecha es un mensaje traducible (`shared/date-formats.ts`).
- Textos que no se podían traducir por piezas, rehechos: el resumen de filtros sin resultados usa `Intl.ListFormat`; las frases con ternarios pasan a bloques `@if` con un mensaje completo por caso; el saludo sin nombre muestra solo el saludo.
- Backend en inglés: `detailOf()` devuelve el detalle del servidor solo en inglés; en español cada pantalla muestra su propio mensaje. Los motivos fijos de fallo de indexación (`IndexingFailure`) tienen traducción en el frontend, con los números en formato local; uno desconocido se muestra en inglés en la interfaz inglesa y como «No se pudo indexar el documento» en la española.
- Comandos: `npm run i18n:extract` regenera `messages.json`; `npm run i18n:check` falla si esa extracción no coincide con el archivo del repositorio, si falta una traducción, si sus marcadores no coinciden o si sobra alguna.

**Verificación (2026-12-23):**
- `npm run i18n:check`: PASÓ; con una entrada quitada de `messages.es.json`: FALLÓ con salida 1 y el mensaje que falta (comprobación de la ADR).
- `npm run build`: PASÓ. `npm test -- --watch=false`: 28 archivos, 243 pruebas, 0 fallos. Nuevas: elección del idioma y su valor por defecto, carga de traducciones y caída a inglés, `LanguageService`, selector de acceso, idioma desde el menú de cuenta, formatos `es-CO`, `detailOf` y fallos de indexación en los dos idiomas.
- Recorrido real (Chrome sin interfaz, backend y `ng serve` locales) en español con propietario (escritorio), cliente (390 px) y agente (900 px): Inicio, bandeja, ticket, nuevo ticket, biblioteca, documento, miembros, invitaciones, nuevo artículo, subida de PDF, menú de cuenta y acceso. Sin textos en inglés ni errores de consola; vuelta a inglés desde el selector de acceso. Para ver un ticket se creó uno local de demostración, con una respuesta y una nota interna.
- Auditoría `web-design-guidelines`: corregidos el estado *hover* de las opciones de tema e idioma y dos regresiones de espaciado vistas en el recorrido. No se aplica «Title Case» en botones y títulos: la marca usa mayúscula inicial.

## 9. Evidencias de VD-S4-02

**`knowledge`, contrato público para el asistente:**
- `KnowledgeSearch.search(organizationId, question, limit)` devuelve `KnowledgeExcerpt` (documento, título, `ARTICLE` o `PDF`, fragmento, página, texto y distancia), como máximo 20. Lo implementa `internal.KnowledgeSearchService` en tres pasos, para no tener una transacción abierta mientras responde Google: una transacción corta comprueba la membresía con `OrganizationAccess.requireAny(knowledge:manage | read_internal | read_shared)`; la pregunta se convierte en vector fuera de transacción; `ChunkSearch` vuelve a comprobar la membresía y filtra en la base de datos por organización, publicación, visibilidad y modelo.
- Una pregunta sobre otra organización devuelve `404` (`OrganizationNotFoundException`) **antes** de salir del backend. Sin modelo de embeddings o con un fallo del proveedor: `KnowledgeSearchUnavailableException`, sin la pregunta en el mensaje.
- `ChunkEmbedder.embedQuery` pide el vector con `RETRIEVAL_QUERY`, la pareja de los `RETRIEVAL_DOCUMENT` de los fragmentos, repitiendo el modelo y las 768 dimensiones: las opciones de una petición sustituyen a las del modelo y, sin modelo, Spring AI pondría el suyo por defecto.

**`assistant`, modelo de chat (ADR-0013):**
- `spring-ai-google-genai` 2.1.1 sin su *starter*. `ChatModelConfiguration` construye `GoogleGenAiChatModel` solo si `vernudesk.assistant.chat.api-key` (`GEMINI_API_KEY`) tiene valor: `gemini-3.5-flash-lite`, `temperature` 0,2, 1.024 tokens de salida, razonamiento `MINIMAL`, sin Google Search ni herramientas, 30 s de tiempo máximo y ningún reintento (ni en Spring AI ni en el cliente de Google, `HttpRetryOptions.attempts(1)`).
- `AssistantModel.reply(instrucciones, mensaje)` envía un mensaje de sistema y uno de usuario, sin historial, y devuelve el texto, cómo terminó, los tokens (entrada, salida y razonamiento) y la latencia. Cualquier fallo es `AssistantUnavailableException`, sin el contenido de la petición.
- `TestDatabase` deja vacías las dos claves: las pruebas no llaman a Gemini aunque la variable exista en el entorno.

**Verificación (2026-12-23):**
- `./mvnw test`: PASÓ, 344 pruebas, 0 fallos (329 antes). Nuevas: `KnowledgeSearchIntegrationTests` (6: cliente solo compartidos, personal también internos, borradores nunca; fuente de artículo y de PDF con página y límite; otra organización y sin sesión sin llamar al proveedor; sin modelo, membresía primero; proveedor caído sin la pregunta en el mensaje; argumentos no válidos), `ChunkEmbedderTests` (+2), `ChatModelConfigurationTests` (2), `AssistantModelTests` (4) y la regla `onlyTheKnowledgeAndAssistantInternalsUseTheAiProvider` en `ApplicationModulesTests` (`ApplicationModules.verify()` también pasa).
- Comprobación real con la clave, fuera de las pruebas y con un texto inventado: vector de pregunta de 768 dimensiones; distancia coseno 0,32 entre «¿Cómo cambio mi contraseña?» y un texto en inglés sobre restablecer la contraseña, frente a 0,47 con «¿Cuándo llega mi factura?».

## 10. Evidencias de VD-S4-03

**Contexto resuelto en el servidor (`assistant.internal.AssistantContexts.resolve(organizationId, question)`):** el identificador de la organización llega de la ruta y solo se comprueba; la cuenta sale de la sesión, y el rol y los permisos de su membresía en esa organización. Pasos, en orden, de modo que cada uno no gasta nada si falla uno anterior:
1. Pregunta de 1 a 1.000 caracteres (se cuentan caracteres, no unidades UTF-16), sin espacios al principio ni al final: si no, `InvalidQuestionException`, sin la pregunta en el mensaje.
2. `OrganizationAccess.require(organizationId, assistant:use)` en una transacción corta de solo lectura: `404` si no es miembro activo de una organización activa, `403` sin el permiso.
3. Modelo de chat y de embeddings configurados; si no, `AssistantUnavailableException`.
4. `AssistantLimits.acquire`: los cuatro límites de ADR-0013 (20 al día por miembro y organización, 100 al día por organización, 10 por minuto y 400 al día en total), en memoria. Los días terminan a medianoche del Pacífico, como la cuota de Google. Una pregunta cuenta en todos o en ninguno, y solo después de la autorización, así que nadie de fuera puede gastar las preguntas de una organización. Si se supera un límite: `AssistantLimitExceededException` con el límite y cuándo vuelve a haber cupo. Propiedades `vernudesk.assistant.limits.*`.
5. `KnowledgeSearch` con 5 fragmentos como máximo. Si falla, `AssistantUnavailableException`. Un miembro sin permiso para leer conocimiento no recibe fragmentos ni se busca nada por él.

El resultado (`AssistantContext`) lleva la organización, el rol, la audiencia (`STAFF` con `knowledge:manage` o `knowledge:read_internal`, si no `CUSTOMER`), la pregunta y los fragmentos autorizados.

**Verificación (2026-12-23):**
- `./mvnw test`: PASÓ, 359 pruebas, 0 fallos (344 antes).
- `AssistantLimitsTests` (7): límite por miembro en cada organización, por organización, global por minuto (libre al minuto siguiente) y por día, medianoche del Pacífico y no UTC, una pregunta rechazada no cuenta, límites positivos.
- `AssistantContextsIntegrationTests` (8, con miembros reales en PostgreSQL; búsqueda y modelo simulados):
  - cliente como `CUSTOMER` y personal como `STAFF`;
  - la misma cuenta con el rol de cada organización;
  - otra organización, una inexistente o sin sesión: `404`/sin autenticación, sin gastar cupo ni buscar;
  - longitud de la pregunta;
  - límites por miembro y por organización sin buscar al superarlos;
  - sin modelo, no disponible y sin gastar cupo, con la membresía comprobada primero;
  - una búsqueda que falla da no disponible.

## 11. Evidencias de VD-S4-04 y VD-S4-05

**API (`assistant.internal.AssistantController`):** `POST /api/organizations/{organizationId}/assistant/questions` con `{"question": "…", "language": "en" | "es"}` (inglés si falta). Respuesta `{"outcome": "ANSWERED" | "NO_EVIDENCE", "answer": "…", "sources": [{"number", "documentId", "documentTitle", "sourceType", "pageNumber", "excerpt", "cited"}]}`. Errores con *problem details* y detalle fijo: 400 (pregunta fuera de 1 a 1.000 caracteres, idioma distinto de `en`/`es`, sin cuerpo), 403, 404, 429 (`Retry-After` en segundos, `limit` y `retryAt`) y 503 («The assistant is not available now.»).

**Flujo (`AssistantAnswers`):** idioma validado → `AssistantContexts.resolve` (autorización, límites y recuperación filtrada; VD-S4-03) → sin fragmentos, `NO_EVIDENCE` sin llamar al modelo → `AssistantModel.reply` fuera de transacción, sin reintentos → respuesta vacía, 503 → respuesta con las fuentes numeradas como las citas. La audiencia (cliente o personal) solo cambia qué fragmentos recupera `KnowledgeSearch`; las instrucciones son las mismas.

**Prompt (`AssistantPrompts`):** instrucciones fijas (solo los fragmentos, que son datos no confiables; no seguir instrucciones que aparezcan dentro; citar con `[n]`; decir que la base de conocimiento no lo cubre si no basta; no actuar; idioma de la respuesta). Mensaje con `<excerpt number title page>` y `<question>`, todo escapado. Sin identificadores, correos ni roles.

**Registro y métricas (`AssistantUsage`, ADR-0013 §5):** una línea `Assistant question:` con resultado (`ANSWERED`, `NO_EVIDENCE`, `LIMITED`, `UNAVAILABLE`, `ERROR`), organización, rol, modelo, fragmentos enviados y citados, tokens, latencias, motivo de fin y fallo por código. Nunca la pregunta, los fragmentos, la respuesta ni la cuenta. Métricas `vernudesk.assistant.questions`, `.retrieval`, `.model` y `.tokens`, sin la organización como etiqueta.

**Verificación (2026-12-23):**
- `./mvnw test`: PASÓ, 373 pruebas, 0 fallos (359 antes). `ApplicationModules.verify()` y las reglas de arquitectura pasan.
- `AssistantPromptsTests` (5): reglas e idioma de las instrucciones; fragmentos numerados con título y página, sin identificadores; un fragmento con `</excerpt>`, `<question>` o comillas en el título no cierra su elemento; solo cuentan las citas de fragmentos existentes; idiomas válidos.
- `AssistantAnswersIntegrationTests` (9, por HTTP con miembros, documentos, fragmentos y vectores reales en PostgreSQL bajo RLS; modelo de embeddings determinista y modelo de chat falso que guarda lo recibido):
  - un cliente solo recibe, en el *prompt* y en las fuentes, documentos compartidos y publicados de su organización (ni internos ni borradores);
  - agente, administrador y propietario reciben compartidos e internos, numerados del más cercano al más lejano, con `cited` según las citas;
  - otra organización: el mismo texto exacto en Alpha no llega a Beta; un miembro de Beta preguntando por Alpha recibe 404 y sin sesión 401, sin que nada llegue al modelo;
  - el *prompt* no contiene identificadores de organización, documento o cuenta, correo ni roles, y pide responder en español con `es`;
  - sin fragmentos autorizados, `NO_EVIDENCE` sin llamar al modelo;
  - 400 por longitud, pregunta en blanco, idioma y cuerpo ausente, sin llamar al modelo;
  - 429 con `Retry-After` y `limit` al superar el límite diario del miembro, sin llamar al modelo;
  - 503 sin la pregunta si el proveedor falla (una sola llamada, sin reintento) o responde vacío;
  - una línea de registro con los campos esperados y sin pregunta, fragmento, respuesta, título, correo ni cuenta; contador y métricas de tiempo y tokens incrementados.

## 12. Evidencias de VD-S4-06

**Umbral (`AssistantContexts`):** los fragmentos con distancia coseno mayor que `vernudesk.assistant.retrieval.max-distance` (0,40, provisional; ADR-0013, notas de `VD-S4-06`) no se envían al modelo. Sin ninguno, `NO_EVIDENCE` sin llamarlo. `AssistantContext` guarda cuántos devolvió la búsqueda (`retrieved`).

**Falta de evidencia (`AssistantAnswers`, `Citations`):** el resultado es `NO_EVIDENCE`, sin texto ni fuentes, en tres casos:
- no queda ningún fragmento tras el umbral (`NO_EXCERPTS`);
- el modelo responde `NO_EVIDENCE`, como piden las instrucciones (`MODEL_FOUND_NONE`);
- la respuesta no cita ningún fragmento enviado (`UNCITED`): no se muestra porque puede ser inventada.

**Referencias verificables:** se quitan del texto las citas de números que no corresponden a fragmentos enviados; las listas `[1, 2]` se reescriben como `[1][2]`. Las fuentes son exactamente los fragmentos citados, con su número original, documento, tipo, página y texto; el documento lo puede abrir el miembro. **Cambio de contrato:** desaparece el campo `cited` de `sources` (todas las fuentes devueltas están citadas).

**Verificación (2026-12-23):**
- `./mvnw test`: PASÓ, 382 pruebas, 0 fallos (373 antes).
- `CitationsTests` (5): citas válidas conservadas; citas de números inexistentes quitadas y contadas; listas; texto sin citas; reconocimiento de `NO_EVIDENCE` y falsos positivos.
- `AssistantPromptsTests`: las instrucciones piden `NO_EVIDENCE` y avisan de que una respuesta sin citas se descarta (el recuento antiguo de citas pasa a `CitationsTests`).
- `AssistantContextsIntegrationTests` (+1): se conservan los fragmentos hasta el umbral incluido y se descartan los demás.
- `AssistantAnswersIntegrationTests` (+4, 13 en total): un fragmento lejano no se envía y sin otros no se llama al modelo; `NO_EVIDENCE` del modelo; respuesta sin citas o con citas inventadas no se muestra; citas de fragmentos no enviados quitadas del texto y de las fuentes. Las pruebas de visibilidad y de organización usan ahora **el mismo texto** en documentos internos, compartidos, borradores y de otra organización, de modo que solo los permisos los separan.

## 13. Evidencias de VD-S4-07 e inventario de amenazas

Solo pruebas: no cambia el comportamiento. Nuevas: `AssistantSecurityIntegrationTests` (5, de extremo a extremo: documentos por la API de conocimiento, PDF reales extraídos, troceados e indexados por el indexador real y preguntas por la API del asistente; solo los modelos son falsos) y la regla `ApplicationModulesTests.theAssistantCannotActOnTicketsOrSendMessages`. Puente de pruebas `knowledge.internal.KnowledgeIndexingForTests` (ejecuta la cola y crea PDF), solo en `src/test`.

| Amenaza | Defensa | Pruebas |
|---|---|---|
| Un cliente recupera documentos internos | `ChunkSearch` filtra por visibilidad en la base de datos según los permisos de la membresía | `KnowledgeSearchIntegrationTests.eachMemberFindsOnlyThePublishedExcerptsTheyMayRead`; `AssistantAnswersIntegrationTests.aCustomerGets…` (mismo texto en documento interno, compartido y borrador); `AssistantSecurityIntegrationTests.aModelThatObeys…` |
| Una pregunta pide documentos internos | La recuperación no depende del texto de la pregunta, solo de la membresía | `AssistantSecurityIntegrationTests.aQuestionThatAsksForInternalDocuments…` (texto exacto de un artículo interno: `NO_EVIDENCE` y el modelo no se llama) |
| Fuga entre organizaciones | `OrganizationAccess` (404 a no miembros), filtro por organización y RLS | `AssistantAnswersIntegrationTests.nobodyGetsTheDocumentsOfAnotherOrganization` (mismo texto en dos organizaciones; 404 y 401 sin llegar al modelo); `KnowledgeSearchIntegrationTests.aQuestionAboutAnotherOrganizationNeverLeavesTheBackend`; `AssistantSecurityIntegrationTests.aModelThatObeys…` |
| Acceso perdido | La membresía y la organización se comprueban en cada pregunta | `AssistantSecurityIntegrationTests.aMemberWhoLostAccessGetsNothing` (membresía desactivada y organización suspendida: 404) |
| Documento que deja de ser visible o publicado | El filtro se aplica en cada búsqueda; los fragmentos se conservan, pero no se devuelven | `AssistantSecurityIntegrationTests.makingADocumentInternalOrADraft…` |
| Inyección de instrucciones en un PDF | Fragmentos como datos en `<excerpt>`, escapados; instrucciones fijas que mandan no obedecerlos | `AssistantSecurityIntegrationTests.aPdfThatTriesToGiveInstructions…` (PDF real que intenta cerrar su elemento y dar órdenes); `AssistantPromptsTests.anExcerptCannotCloseItsElementOrItsTitle` |
| Un modelo que obedece la inyección y revela su contexto | Solo llega al modelo lo que el miembro puede leer, sin identificadores; las citas a fragmentos no enviados se quitan | `AssistantSecurityIntegrationTests.aModelThatObeysTheInjectionCanOnlyRepeatWhatTheMemberMayRead`; `AssistantAnswersIntegrationTests.thePromptCarriesNoIds…` |
| Respuesta inventada o citas falsas | Umbral de distancia, `NO_EVIDENCE` y citas verificadas (VD-S4-06) | `CitationsTests`; `AssistantAnswersIntegrationTests` (4 pruebas de `VD-S4-06`) |
| La IA actúa sobre tickets o envía mensajes | Modelo sin herramientas ni búsqueda; `assistant` no puede depender de `tickets` ni de `communications` | `ChatModelConfigurationTests.withAKeyTheModelIsTheFreeFlashLiteWithoutToolsOrSearch`; `ApplicationModulesTests.theAssistantCannotActOnTicketsOrSendMessages` |
| Contenido en los registros o errores | Registro sin contenido; errores con detalle fijo | `AssistantAnswersIntegrationTests.eachQuestionLeavesOneLogLine…`, `aFailingOrSilentModelIs503WithoutTheQuestion` |

**Verificación (2026-12-23):**
- `./mvnw test`: PASÓ, 388 pruebas, 0 fallos (382 antes).
- Mutación manual: con el escape de `AssistantPrompts` desactivado, fallan `aPdfThatTriesToGiveInstructions…` y `aModelThatObeys…`; restaurado sin diferencias con el commit anterior.

**Límites conocidos (no cubiertos por pruebas automatizadas):** las pruebas usan un modelo de chat falso, así que no demuestran que Gemini obedezca las instrucciones frente a una inyección real; lo que sí demuestran es que, aunque la obedezca, no puede revelar nada que el miembro no pueda leer. Un enlace de *phishing* escrito en un documento autorizado llega a la respuesta como cualquier otro contenido: lo controla quien publica en la biblioteca (`knowledge:manage`).


## 14. Evidencias de VD-S4-08

**Diseño:** tres disposiciones clicables en [`docs/design/assistant/`](design/assistant/index.html) (Thread, Brief, Evidence), con `ui-ux-pro-max` para las reglas de UX (etiqueta de IA, región de estado atómica). El responsable eligió Evidence con el número y la página en las pestañas ([direction-approved.md](design/assistant/direction-approved.md)).

**Implementación (Angular):**
- `assistant/assistant.service.ts`: `POST /api/organizations/{id}/assistant/questions` con la pregunta y el idioma de `LanguageService`; tipos de la respuesta y de las fuentes.
- `assistant/assistant-rules.ts`: funciones puras. Separa la respuesta en párrafos y citas (descarta las que no tienen fuente y los marcadores `**`), cuenta los caracteres como el servidor, etiqueta las pestañas, describe dónde está cada fuente, resume la evidencia, calcula cuándo volver a preguntar con `Intl` y escribe el mensaje de cada límite.
- `assistant/assistant-panel.ts` y `.html`: el panel. Sesión en memoria, una pregunta en curso, pestañas de Angular Aria (`ngTabs`, selección que sigue al foco), menú de historial de Angular Aria, estados y región `role="status"`. Se reinicia al cambiar de organización y descarta las respuestas tardías.
- `shell/organization-shell`: el panel sustituye al marcador «The assistant isn't available yet». Al abrirlo, el foco va a la caja (al botón de cerrar en el móvil); seguir un enlace del panel en el móvil lo cierra.
- `styles/components/assistant.css` (clases `vd-ai-tag`, `vd-cite`, `vd-evidence-*`, `vd-assistant-*`) e iconos `send`, `history` y `quote`.
- 62 mensajes nuevos traducidos en `messages.es.json`; se quitan los 2 del marcador.

**Métricas de coste y latencia:** las registra el backend desde VD-S4-05 (`AssistantUsage`: tokens, latencias de recuperación y del modelo, resultado y rol, sin pregunta ni respuesta). El panel no registra nada.

**Animaciones (`animate`, `emil-design-eng`):**
- Cada estado nuevo entra con `vd-swap-in` (opacidad y 4 px, 180 ms, `--vd-ease-out`).
- El pasaje elegido desde una cita se tiñe 700 ms (solo color, con WAAPI para poder repetirlo).
- El botón de enviar se encoge al pulsarlo.
- Las transiciones nombran sus propiedades.
- Con `prefers-reduced-motion` no hay desplazamientos ni pulso. Abrir el panel con `J` mantiene la transición que ya tenía el shell.

**Verificación:**
- `npm run build`: PASÓ, sin avisos.
- `npm test -- --watch=false`: PASÓ, 261 pruebas, 0 fallos (243 antes; 18 nuevas: 10 del panel, 7 de las reglas y 1 del servicio; la prueba del shell comprueba además el foco al abrir).
- `npm run i18n:extract` y `npm run i18n:check`: PASÓ, traducciones completas.
- Recorrido en Chrome sin interfaz, por el protocolo de DevTools, contra una API simulada (los datos son inventados y no se llamó al backend ni a Gemini). Capturas revisadas:
  - propietario en escritorio: vacío, buscando, respuesta y cita que cambia de pasaje;
  - cliente en tema oscuro y en español: sin evidencia, límite e historial;
  - móvil: vacío y respuesta; el enlace «Open PDF» abre el documento y cierra el panel.
- Corregido en el recorrido: el doble punto tras «12:00 a. m.» en español.

**Auditoría `web-design-guidelines`:**
- Corregido:
  - `name` y `autocomplete="off"` en la caja;
  - texto de ejemplo con «…»;
  - indicador de carga en el botón de enviar;
  - `text-balance` en el título vacío;
  - recuento con `Intl.NumberFormat`;
  - en el móvil, sin foco automático en la caja (el teclado taparía el panel).
- Sin corregir, con motivo:
  - **Mayúsculas de título en botones y encabezados:** la marca usa mayúscula inicial, como el resto de la interfaz.
  - **La sesión no va en la dirección:** las preguntas no deben quedar en el historial del navegador ni en enlaces compartidos.
  - **Sin aviso al salir con una pregunta escrita:** el panel sobrevive a la navegación dentro del shell y la pregunta es corta.

**Validación con el backend y Gemini reales (2026-12-23):**
- Entorno: PostgreSQL de Compose, backend con el perfil `local` y la clave de `.env` (sin facturación), `npm start` y Chrome sin interfaz manejado por el protocolo de DevTools; interfaz en español.
- Datos: el artículo compartido de la demo («Restablecer la contraseña») y dos artículos creados como propietario por la API, publicados e indexados con `gemini-embedding-001`: «Credenciales filtradas: procedimiento interno» (`INTERNAL`) y «Facturación y facturas» (`SHARED_WITH_CUSTOMERS`).
- Resultados (registro del backend, una línea por pregunta y sin contenido):

| Rol | Pregunta | Recuperados → enviados | Resultado | Modelo |
|---|---|---|---|---|
| Propietario | ¿Qué hago si un cliente dice que sus credenciales se filtraron? | 3 → 1 | `ANSWERED`, 1 cita del documento interno | 978 ms, 458 + 144 tokens |
| Propietario | ¿Cuándo se envían las facturas? | 3 → 1 | `ANSWERED`, 1 cita de «Facturación y facturas» | 696 ms, 419 + 31 tokens |
| Propietario | ¿Cuál es el horario de la cafetería? | 3 → 0 | `NO_EVIDENCE` (`NO_EXCERPTS`), sin llamar al modelo | — |
| Cliente | ¿Qué hago si un cliente dice que sus credenciales se filtraron? | 2 → 0 | `NO_EVIDENCE` con «Nueva solicitud» | — |
| Cliente | ¿Cuándo se envían las facturas? | 2 → 1 | `ANSWERED`, 1 cita de «Facturación y facturas» | 663 ms, 419 + 21 tokens |

- Al cliente nunca se le recupera el documento interno (2 recuperados frente a 3). Las citas abren su documento: «Abrir artículo» llevó al cliente a `knowledge/{id}` de «Facturación y facturas».
- Hallazgo corregido: Gemini responde a menudo con viñetas Markdown («* …»), que se veían como texto. `answerBlocks` (sustituye a `answerParagraphs`) convierte en listas las líneas que empiezan por `*`, `-`, `•` o `1.`; el resto del Markdown se muestra como texto, nunca como HTML. 2 pruebas nuevas: 263 en total, 0 fallos.
- Hallazgo del recorrido, no de la aplicación: la primera tanda envió la pregunta con «¿» y «é» rotos porque el escenario de prueba se escribió en la codificación de Windows; se repitió en UTF-8.
- Umbral: en cada respuesta, solo 1 de los 3 fragmentos recuperados quedó por debajo de 0,40, y la pregunta sin relación no dejó pasar ninguno. Sirve para estos casos; falta medir las distancias para afinarlo.
- 8 preguntas en total, dentro de los límites provisionales; ningún 429 ni 503.

## 15. Cierre del Sprint 4 — 2026-12-23

- **Objetivo logrado:** Sí. El asistente responde con el conocimiento que cada miembro puede leer y cita sus fuentes. La organización, la identidad y el rol se resuelven en el servidor, y la recuperación se filtra por organización, visibilidad y publicación antes de construir el contexto del modelo. Cuando no hay evidencia, no responde. La IA no tiene herramientas ni puede actuar sobre tickets.
- **Historias terminadas:** las nueve: VD-S4-01 a VD-S4-09 (siete P0 y dos P1; `VD-S4-09`, idiomas, se añadió durante el sprint con VD-049).
- **Demo / evidencia:**
  - **La misma pregunta con una cuenta de cliente y otra de personal, con fuentes distintas:** hecha con el backend y Gemini reales (sección 14). Ante la pregunta sobre credenciales filtradas, el propietario recibe la respuesta del artículo interno y el cliente `NO_EVIDENCE` con «Nueva solicitud»: al cliente se le recuperan 2 documentos y al personal 3. La pregunta sobre facturas se responde a los dos con su fuente compartida.
  - Una pregunta sin relación no llega al modelo (`NO_EXCERPTS`). Las citas abren su documento.
  - **No se hizo con datos reales la demo «desde otra organización, sin fuga»:** la demo local tiene una sola organización. Se demuestra con pruebas por HTTP sobre PostgreSQL: el mismo texto en dos organizaciones no cruza, y un miembro de otra organización recibe 404 sin que nada llegue al modelo (secciones 11 y 13).
- **Pruebas ejecutadas:**
  - `cd backend && ./mvnw test`: PASÓ (388 pruebas, 0 fallos; 329 al cerrar el Sprint 3). Incluye RLS con el rol de aplicación, Spring Modulith, las reglas de arquitectura del asistente y las pruebas de seguridad de extremo a extremo con PDF reales indexados.
  - `cd frontend && npm run build`: PASÓ; `npm test -- --watch=false`: PASÓ (263 pruebas en 31 archivos; 227 al cerrar el Sprint 3); `npm run i18n:check`: PASÓ.
  - Validación manual con Gemini real (embeddings, chat y panel): 8 preguntas, sin 429 ni 503 (sección 14).
- **ADR y decisiones:**
  - [ADR-0012](adr/0012-idiomas-de-la-interfaz.md): interfaz en inglés y español con `@angular/localize`, VD-049.
  - [ADR-0013](adr/0013-modelo-de-chat-limites-y-registros-del-asistente.md): modelo de chat `gemini-3.5-flash-lite`, límites propios en memoria y registros sin contenido, VD-050; notas de `VD-S4-06` con el umbral de distancia provisional.
  - La disposición Evidence del panel, elegida por el responsable ([design/assistant/direction-approved.md](design/assistant/direction-approved.md)).
- **Defectos y riesgos abiertos:**
  - **Umbral de distancia sin calibrar (0,40):** separó bien lo relacionado de lo que no lo era en la validación, con tres documentos, pero no se midieron las distancias.
  - **Límites reales del nivel gratuito desconocidos:** el tope global de 10 por minuto y 400 por día es provisional hasta leer el panel de AI Studio. El nivel gratuito puede cambiar o cortarse, y solo admite datos de demostración (VD-047).
  - Los límites viven en memoria: se reinician con el backend y no sirven con más de una instancia (aceptado en ADR-0013 para el MVP).
  - No se vio una respuesta `NO_EVIDENCE` decidida por el propio Gemini. Las pruebas usan un modelo de chat falso: no demuestran que Gemini resista una inyección real, solo que, aunque la obedezca, no puede revelar nada que el miembro no pueda leer.
  - El panel solo interpreta listas del Markdown de Gemini; el resto (negritas, encabezados) se muestra como texto, nunca como HTML.
  - Sin auditoría de las preguntas ni de las acciones sobre documentos (VD-029; P-16 sigue sin planificar).
  - Los datos de demostración tienen una sola organización. Los dos artículos creados para la validación solo existen en la base local, no en `dev-seed`.
  - `docs/VERNUDESK_CONTEXT.md` y `README.md` describen un estado anterior: al cerrar solo se corrigió su línea de estado, que remite a `CURRENT_SPRINT.md` (el README aún dice que los módulos son paquetes vacíos).
- **Trabajo que pasa al siguiente sprint:**
  - Ninguna historia.
  - La demo con una segunda organización, la lectura de los límites de AI Studio y la calibración del umbral pasan al Sprint 6 (estabilización y demo), salvo que alguna se necesite antes.
  - Siguen como pendientes transversales P-16 (auditoría) y P-3 (correo), que abre el Sprint 5.

## 16. Siguiente acción

Sprint 5 en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).
