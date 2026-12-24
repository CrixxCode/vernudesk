# VernuDesk — Sprint actual

> **Sprint:** 5 — Email y métricas básicas
> **Estado:** EN CURSO (iniciado el 2026-12-23)
> **Última actualización:** 2026-12-23
> **Sprint anterior:** [Cierre del Sprint 4](docs/SPRINT_4_CIERRE.md) · [Cierre del Sprint 3](docs/SPRINT_3_CIERRE.md) · [Cierre del Sprint 2](docs/SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](docs/SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-5--email-y-métricas-básicas) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** completar los canales acordados (tickets desde correo y notificaciones salientes) y cerrar el flujo funcional del MVP con un dashboard mínimo.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Correo en el MVP (VD-003, AGENTS.md §2):** el correo entrante **solo crea tickets**; las notificaciones son salientes y las respuestas se hacen en el portal. No hay correo bidireccional ni se procesan respuestas de hilos como comentarios.
- **Proveedor de correo (P-3, abierto):** recepción por *webhook* y envío saliente, direcciones por organización y tratamiento de remitentes desconocidos. Lo decide el responsable con `VD-S5-01` (ADR nuevo). El proyecto se financia solo: se proponen primero opciones gratuitas o muy baratas, y el desarrollo local no debe depender de una cuenta de pago.
- **Asincronía (VD-028):** las notificaciones se emiten tras confirmar la operación, con persistencia, reintentos e idempotencia (Transactional Outbox o el registro de publicaciones de Spring Modulith). Sin RabbitMQ, Kafka ni un servicio *worker* aparte. La cola de indexación (ADR-0010) es el precedente de cola propia en PostgreSQL.
- **Módulo `communications`:** existe vacío y hoy solo puede depender de `organizations` y `tickets`. Si necesita `identity` (por ejemplo, buscar al cliente por su dirección con `EmailAddresses` o `AccountDirectory`), es una dependencia nueva de un módulo (P-14) y se acuerda antes.
- **Contexto RLS:** un *webhook* no trae sesión. Fijar el contexto de la organización a partir de la dirección receptora es un caso nuevo fuera de las excepciones de AGENTS.md §6 y **necesita un ADR**, igual que ADR-0007, ADR-0008 y ADR-0010.
- **Seguridad (AGENTS.md §8):** verificar la autenticidad del *webhook*, la pertenencia a la organización y la idempotencia; el correo es entrada no confiable (tipo, tamaño, adjuntos e inyección). Un remitente desconocido nunca obtiene acceso implícito.
- **Dashboard (VD-S5-07):** métricas de la organización activa, con `OrganizationAccess.require(…)`; sus consultas pueden vivir en `tickets` (no se crea un módulo de dashboards).
- **Fuera de alcance salvo aprobación (VD-039):** varias bandejas por organización, preferencias de notificación, plantillas versionadas, centro de notificaciones en la aplicación y resúmenes del diseño de datos v1.0.
- **Mejoras del asistente antes del correo (2026-12-23, a petición del responsable):** `VD-S5-09` a `VD-S5-13` se hacen antes de `VD-S5-01`. Las tres primeras no cambian decisiones. La conversación (`VD-S5-12`) sí cambia ADR-0013: [ADR-0014](docs/adr/0014-conversacion-del-asistente.md) aceptado el 2026-12-24 (VD-051) con todas las opciones recomendadas. El historial (`VD-S5-13`, [ADR-0015](docs/adr/0015-historial-de-conversaciones-del-asistente.md), VD-052) se hizo también antes del correo, a petición del responsable.
- **Interfaz (VD-031, VD-044, VD-049):** cada vista nueva pasa por `ui-ux-pro-max`, las animaciones de Emil Kowalski y la auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir; todo texto nuevo se traduce al español en la misma historia.

## 2. Backlog del Sprint 5

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S5-09` | P1 | BE | Umbral de distancia del asistente calibrado con datos de demostración y Gemini real; distancias en el registro | — | Completado (evidencias en la sección 8) |
| `VD-S5-10` | P1 | BD | Datos de demostración: segunda organización y biblioteca de artículos en las dos | — | Completado (evidencias en la sección 8) |
| `VD-S5-11` | P1 | FE | Markdown seguro en las respuestas del panel: encabezados, negrita, cursiva y código | — | Completado (evidencias en la sección 8) |
| `VD-S5-12` | P1 | BE/FE | Conversación: saludos y mensajes sin fuentes, y seguimiento de las preguntas anteriores | [ADR-0014](docs/adr/0014-conversacion-del-asistente.md) aceptado (VD-051); hilo A elegido | Completado (2026-12-24) |
| `VD-S5-13` | P1 | BE/FE | Historial de conversaciones del asistente | [ADR-0015](docs/adr/0015-historial-de-conversaciones-del-asistente.md) aceptado (VD-052); lista dentro del panel, antes de `VD-S5-01` | Completado (purga provisional, P-18) |
| `VD-S5-01` | P0 | DOC | Proveedor de correo con recepción por *webhook* y envío saliente; ADR y costes (resuelve P-3) | Decisión del responsable | Pendiente |
| `VD-S5-02` | P0 | BE | Dirección receptora asociada a la organización y autenticidad del *webhook* verificada | VD-S5-01 | Pendiente |
| `VD-S5-03` | P0 | BE | Ticket desde correo **solo** si el remitente es cliente autorizado de esa organización | VD-S5-02 | Pendiente |
| `VD-S5-04` | P0 | BE/BD | Sin duplicados: identificador estable del evento o mensaje e idempotencia | VD-S5-02 | Pendiente |
| `VD-S5-05` | P0 | BE | Notificaciones por creación, asignación y cambio de estado; reintentos sin doble envío intencional | VD-S5-01 | Pendiente |
| `VD-S5-06` | P0 | BE | Los correos indican que las respuestas se hacen en el portal; las respuestas de hilos no se procesan | VD-S5-05 | Pendiente |
| `VD-S5-07` | P0 | FE/BE | Métricas básicas por organización en Angular: abiertos, resueltos, cerrados y distribución por prioridad | — | Pendiente |
| `VD-S5-08` | P1 | BE | Pruebas de errores del proveedor y observabilidad de las entregas fallidas | VD-S5-05 | Pendiente |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| Forma del hilo del asistente | VD-S5-12 (interfaz) | **Cerrado el 2026-12-24**: el responsable eligió la A, evidencia bajo cada respuesta ([`direction-approved.md`](docs/design/assistant-thread/direction-approved.md)) |
| P-3 — proveedor de correo | VD-S5-01 a VD-S5-06 y VD-S5-08 | Abierto; lo decide el responsable con `VD-S5-01` |
| P-18 — purga de conversaciones caducadas en organizaciones sin uso | No bloquea; `VD-S5-13` usa una purga perezosa provisional | Abierto; lo decide el responsable (opciones en [VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)) |
| Contexto RLS para el *webhook* | VD-S5-02, VD-S5-03 | Necesita un ADR (caso nuevo fuera de AGENTS.md §6) |
| Dependencia `communications` → `identity` (P-14) | VD-S5-03 | Por acordar si hace falta buscar al remitente por su dirección |
| P-16 — auditoría | Tickets creados por correo, remitentes rechazados | Abierto; sin módulo `audit` |
| Datos de demostración con una sola organización | Criterios de bandejas y destinatario manipulado | **Cerrado el 2026-12-23** con `VD-S5-10`: `dev-seed` crea también la organización `harbor` |

## 4. Criterios de aceptación del sprint

- [ ] Un mensaje válido dirigido a la bandeja de A crea **un solo ticket en A** aunque el *webhook* se repita.
- [ ] Un remitente no autorizado es rechazado o puesto en cuarentena según la política definida; nunca crea acceso implícito.
- [ ] La manipulación del campo de destinatario no permite crear tickets en otra organización.
- [ ] El cliente recibe una notificación y continúa la conversación en el portal.
- [ ] El dashboard muestra exclusivamente métricas de la organización activa.

**Demo:** enviar un correo de prueba, mostrar el ticket y la notificación, reprocesar el evento y demostrar que no se duplica.
**Riesgo a vigilar:** autenticidad del *webhook*, mapeo erróneo de bandejas y duplicados.

## 5. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos, destinatarios manipulados).
- [ ] Si hay persistencia nueva: migraciones Flyway versionadas (desde `V11`), probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Las pruebas nunca llaman al proveedor de correo real ni a Gemini, ni necesitan claves.
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real; `npm run i18n:check` completo.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio (claves del proveedor solo en `.env`, vacías en `.env.example`).

## 6. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-23 | Sprint 4 cerrado ([SPRINT_4_CIERRE.md](docs/SPRINT_4_CIERRE.md)) con las nueve historias completadas. Sprint 5 iniciado con el backlog del plan | `cd backend && ./mvnw test`: 388 pruebas, 0 fallos. `cd frontend && npm test -- --watch=false`: 263 pruebas, 0 fallos; `npm run build` correcto | `VD-S5-01` |
| 2026-12-23 | Mejoras del asistente pedidas por el responsable antes del correo (`VD-S5-09` a `VD-S5-12`). `VD-S5-10`: `dev-seed` con la organización `harbor` (el agente de demo es cliente allí) y 11 artículos publicados en cola de indexación, idempotente. `VD-S5-09`: distancias de 45 preguntas con Gemini real; umbral de 0,40 a 0,36; distancias en el registro y métrica `vernudesk.assistant.nearest.distance`. `VD-S5-11`: Markdown seguro en el panel. [ADR-0014](docs/adr/0014-conversacion-del-asistente.md) propuesto para `VD-S5-12`, con medidas de recuperación en seguimientos | `./mvnw test`: 391 pruebas, 0 fallos (3 nuevas en `DemoSeedIntegrationTests`). `npm test -- --watch=false`: 267 pruebas, 0 fallos; `npm run build` e `i18n:check` correctos. Gemini real: 11 artículos indexados, 6 preguntas por la API (demo «otra organización, sin fuga» hecha) y capturas del Markdown con la API simulada | Respuestas del responsable a ADR-0014 |
| 2026-12-24 | ADR-0014 aceptado con todas las opciones recomendadas: VD-051 registrada y VD-050 sustituida en parte. Dos prototipos clicables del hilo en [`docs/design/assistant-thread/`](docs/design/assistant-thread/index.html): A, evidencia bajo cada respuesta (recomendada), y B, una banda de evidencia compartida. Simulan saludos sin fuentes, seguimientos, el límite de 4 turnos, «New conversation» y los estados de error | Prototipos recorridos en Chrome sin interfaz: escritorio y móvil, temas claro y oscuro, personal y cliente, sin evidencia, límite, no disponible con «Try again», conversación nueva y frase de ejemplo; capturas en `docs/design/assistant-thread/screenshots/`. Sin cambios de código: pruebas no ejecutadas | Elección del responsable entre A y B |
| 2026-12-24 | `VD-S5-12` completada con la forma A («la evidencia bajo cada respuesta, impleméntala»). Backend: historial opcional en la petición (`ConversationHistory`: 4 turnos y 6.000 caracteres, citas quitadas, 400 si está mal formado), dos búsquedas en los seguimientos unidas por la menor distancia, el modelo se llama siempre, marca `CHAT:` con resultado `CONVERSATION` (`ConversationReply`) y `historyTurns` en el registro. Panel en hilo: evidencia abierta en la última respuesta y plegada en las anteriores, nota «Conversation · no sources needed», línea de memoria y «New conversation». Auditoría `web-design-guidelines`: 2 hallazgos corregidos y 3 no aplicados con motivo ([`direction-approved.md`](docs/design/assistant-thread/direction-approved.md)) | `cd backend && ./mvnw test`: 409 pruebas, 0 fallos. `cd frontend && npx ng test --watch=false`: 273 pruebas, 0 fallos; `npm run build` correcto; `i18n:extract` e `i18n:check` completos. Panel recorrido en Chrome sin interfaz con la API simulada (escritorio, móvil, oscuro y español; el registro de la API simulada confirmó el historial enviado y vaciado tras «New conversation»). **No ejecutado:** prueba con Gemini real de saludos y seguimientos | `VD-S5-01` |
| 2026-12-24 | `VD-S5-12` validada con el backend y Gemini reales (detalle en [ADR-0014](docs/adr/0014-conversacion-del-asistente.md), notas de implementación). Saludos y agradecimientos: `CONVERSATION`. Seguimientos y cambios de tema: encontraron su artículo. Cultura general, chiste e historial manipulado: `NO_EVIDENCE`, sin contenido interno para el cliente. Observación fuera de la historia: las preguntas en inglés sobre artículos en español pueden quedar por encima del umbral de 0,36 | 23 preguntas respondidas por la API en 5 conversaciones (y 6 rechazadas por el tope por minuto) (`demo` y `harbor`, personal y cliente), y 3 en el panel (`ng serve` con el backend real, Chrome sin interfaz): 3 turnos, la nota de conversación, evidencia plegada y abierta, una cita anterior que la abre y «Nueva conversación». Capturas `real-*.png` en `docs/design/assistant-thread/screenshots/`. El registro no contiene el texto de las preguntas. El tope de 10 por minuto dio 429 al superarse | `VD-S5-01` |
| 2026-12-24 | A pedido del responsable, propuesta de historial de conversaciones guardadas: [ADR-0015](docs/adr/0015-historial-de-conversaciones-del-asistente.md) **propuesto**, con las opciones y 8 preguntas. Sin historia ni código: necesita aprobación (VD-039) | Solo documentación: pruebas no ejecutadas | Respuestas del responsable a ADR-0015 |
| 2026-12-24 | ADR-0015 aceptado con todas las opciones recomendadas: VD-052 registrada y VD-051 sustituida en parte. `VD-S5-13` añadida. Dos prototipos clicables del historial en [`docs/design/assistant-history/`](docs/design/assistant-history/index.html): A, lista dentro del panel (recomendada), y B, menú con las recientes y una hoja para gestionarlas. Simulan reanudar, fuentes no disponibles, borrar una o todas con confirmación, conversación llena (409), sin conversaciones y error de carga | Prototipos recorridos en Chrome sin interfaz: escritorio y móvil, temas claro y oscuro, personal y cliente, teclado del menú (flechas y <kbd>Esc</kbd>) y foco tras borrar; capturas en `docs/design/assistant-history/screenshots/`. Sin cambios de código: pruebas no ejecutadas | Elección del responsable entre A y B, y orden respecto a `VD-S5-01` |
| 2026-12-24 | `VD-S5-13` completada con la forma A, antes del correo («la lista dentro del panel, antes del correo, impleméntala»). Backend: `V11` (esquema `assistant`, conversaciones y turnos bajo RLS), `ConversationStore` y `Conversations` (solo la membresía autora, audiencia guardada, 50 conversaciones y 100 turnos con 409, 30 días), `conversationId` en lugar de `history`, cuatro endpoints nuevos y `KnowledgeSearch.passages` para volver a leer las fuentes con los permisos actuales. **Conflicto señalado:** la purga diaria por organización activa (6.A) no se puede construir porque la RLS de las organizaciones impide listarlas. Se usa una purga perezosa provisional y se abre P-18. Panel: lista en lugar del hilo, con búsqueda, grupos por día, abrir y continuar, borrar una o todas con confirmación, fuentes no disponibles, avisos 409 y 404, y retención en el pie. Auditoría `web-design-guidelines`: 1 hallazgo corregido y 2 no aplicados con motivo ([`direction-approved.md`](docs/design/assistant-history/direction-approved.md)) | `cd backend && ./mvnw test`: 425 pruebas, 0 fallos (incluye `ApplicationModulesTests`, el esquema V11 y la RLS con el rol de aplicación). `cd frontend && npx ng test --watch=false`: 283 pruebas, 0 fallos; `npm run build` correcto; `i18n:extract` e `i18n:check` completos. Panel recorrido en Chrome sin interfaz con la API simulada (escritorio y móvil, claro y oscuro, inglés y español); capturas `impl-*.png` en `docs/design/assistant-history/screenshots/`. **No ejecutado:** prueba del historial con el backend y Gemini reales | `VD-S5-01` |
| 2026-12-24 | `VD-S5-13` validada con el backend y Gemini reales (detalle en [ADR-0015](docs/adr/0015-historial-de-conversaciones-del-asistente.md), notas de implementación). Conversación creada, continuada desde la base de datos (`historyTurns` 0, 1, 2), listada, abierta con sus fuentes y borrada. Aislamiento con 404 para otro miembro, otra organización, la misma cuenta en otra organización y el operador. Fuente despublicada mostrada como no disponible y restaurada. **Observación fuera de la historia:** un seguimiento tras un agradecimiento pierde el tema, porque la segunda búsqueda de ADR-0014 usa la pregunta anterior aunque fuera `CONVERSATION`. Se propone usar la última pregunta con fuentes, pendiente de aprobación | 8 preguntas a Gemini: 6 por la API (`demo` y `harbor`, propietario, administrador y cliente) y 2 en el panel (`ng serve` con el backend real, Chrome sin interfaz). Los 404 al continuar no gastaron cuota ni llegaron al modelo. En PostgreSQL (solo lectura), las fuentes guardadas son solo referencias y la RLS está forzada en las dos tablas. El registro no contiene preguntas, títulos ni `conversationId`. Capturas `real-*.png` en `docs/design/assistant-history/screenshots/` | Decisión del responsable sobre la segunda búsqueda; después, `VD-S5-01` |
| 2026-12-24 | Segunda búsqueda de los seguimientos corregida a petición del responsable («sí, aplica el cambio de los seguimientos»): **VD-053** registrada, VD-051 sustituida en parte y ADR-0014 y ADR-0015 actualizados. La búsqueda unida usa la última pregunta que no fue `CONVERSATION` (`ConversationHistory.topicQuestion`); si todas lo fueron, solo se busca la pregunta sola. `ConversationHistory.Turn` lleva si el turno fue conversación, y `Conversations.resume` lo toma del resultado guardado. Sin migración | `cd backend && ./mvnw test`: 426 pruebas, 0 fallos. Nueva `aFollowUpRefersToTheNewestTurnThatWasNotConversation`. `aFollowUpIsFound…` cubre pregunta, agradecimiento y seguimiento, y una conversación solo de saludos. `aHistoryCannotWiden…` se adaptó: el tema es un turno sin evidencia y la instrucción plantada va en un turno de conversación. Con Gemini real (agente de `demo`): reembolsos, «¡Muchas gracias!» y «¿Y si tengo un plan anual?» dieron `ANSWERED` con el artículo a 0,167 (antes `NO_EVIDENCE` a 0,329). Frontend sin cambios: no se ejecutó | `VD-S5-01` |

## 7. Siguiente acción única

**`VD-S5-01`: proponer el ADR del proveedor de correo (P-3)** con opciones gratuitas o muy baratas, sin decidirlo por cuenta propia.

Pendiente sin bloquear, que viene del Sprint 4 (previsto para el Sprint 6): límites reales de Gemini en AI Studio y actualización de `README.md` y `docs/VERNUDESK_CONTEXT.md`. La demo «otra organización, sin fuga» y la calibración del umbral quedaron hechas con `VD-S5-09` y `VD-S5-10`.

## 8. Evidencias de VD-S5-09, VD-S5-10 y VD-S5-11

**`VD-S5-10`, datos de demostración (`docker/postgres/dev-seed/demo-data.sql`):**
- **Organización `harbor`** («Harbor Demo») con `owner@harbor.vernudesk.test` (`OWNER`) y `customer@harbor.vernudesk.test` (`CUSTOMER`). `agent@demo.vernudesk.test` es además `CUSTOMER` de `harbor`: la misma cuenta con un rol distinto en cada organización.
- **Biblioteca:** 8 artículos publicados en `demo` (5 compartidos y 3 internos, uno en inglés) y 3 en `harbor` (2 y 1). Todos son texto inventado. Se reutilizan los identificadores de los tres artículos que ya existían en la base local, para no duplicarlos.
- **Indexación:** cada artículo queda en la cola (`knowledge.indexing_jobs`, ADR-0010) con su generación.
- **Idempotencia:** un artículo cuyo título, texto, visibilidad o publicación cambiaron, o cuya indexación falló, vuelve a su versión, sube de generación, pierde sus fragmentos (VD-048) y se encola de nuevo. Los demás no se tocan.
- **Comando nuevo:** `docker compose cp` y `psql -f`, porque la tubería de Windows PowerShell 5.1 rompe las tildes (`docs/ARRANQUE_LOCAL.md`).
- **`DemoSeedIntegrationTests`, de 3 a 6 pruebas:**
  - las cuentas de `harbor` y la cuenta con dos roles;
  - la biblioteca publicada y en cola, con la visibilidad correcta según la API: el cliente ve 5 y el agente 8 en `demo`, y 2 como cliente en `harbor`;
  - repetir el script restaura un artículo cambiado y no toca los demás.
- **Base local:** aplicado dos veces; la segunda no encoló nada. Con la clave, los 11 artículos se indexaron con `gemini-embedding-001` en segundos.

**`VD-S5-09`, umbral de distancia** (detalle en las notas de ADR-0013):
- **Medida:** 45 preguntas con su vector de Gemini (`RETRIEVAL_QUERY`) y su distancia coseno en PostgreSQL, sin llamar al chat.
  - Preguntas con su artículo: de 0,17 a 0,33, con dos excepciones a 0,40 y 0,42.
  - Preguntas sin relación: desde 0,396.
  - Saludos: desde 0,44.
- **Cambio:** `vernudesk.assistant.retrieval.max-distance` pasa de 0,40 a 0,36. Con 0,40, «¿Cuál es el horario de la cafetería?» (0,399) y «¿Cómo sigo mi envío?» (0,396) habrían llegado al modelo.
- **Registro:** cada línea lleva `distances`, solo números con tres decimales, y hay una métrica nueva, `vernudesk.assistant.nearest.distance`. `AssistantContext` guarda las distancias de todo lo recuperado (`retrieved()` sale de ahí).
  - Pruebas: la de umbral lee el valor configurado y comprueba las distancias; la del registro, el formato y la métrica.
- **Gemini real, 6 preguntas por la API:**

| Cuenta y organización | Pregunta | Distancias | Resultado |
|---|---|---|---|
| Propietario, `demo` | ¿Cuál es el horario de la cafetería? | 0,399; 0,499… | `NO_EVIDENCE` (`NO_EXCERPTS`), sin modelo |
| Propietario, `demo` | Me cobraron hace 20 días, ¿me pueden reembolsar? | 0,244; 0,280; 0,408… | `ANSWERED` con «Reembolsos fuera de plazo (interno)» |
| Cliente, `demo` | La misma | 0,244; 0,408… (sin el interno) | `ANSWERED` con «Política de reembolsos» |
| Agente como cliente, `harbor` | ¿Puedo pedir que me devuelvan el dinero? | 0,327; 0,454 | `ANSWERED` con la política de Harbor (saldo a favor) |
| Agente, `demo` | ¿Cómo sigo mi envío? | 0,396; 0,397… | `NO_EVIDENCE` (el artículo es de `harbor`) |
| Cliente, `demo` | Hola | 0,494; 0,521… | `NO_EVIDENCE`: lo que ADR-0014 propone cambiar |

**Verificación del backend:** `cd backend && ./mvnw test`: PASÓ, 391 pruebas, 0 fallos (388 antes).

**`VD-S5-11`, Markdown en el panel:**
- `answerBlocks` conserva un subconjunto seguro:
  - listas, también anidadas, que se aplanan;
  - encabezados, que pasan a ser una línea de entrada en negrita;
  - negrita, cursiva y código en línea, con las citas dentro;
  - quita las marcas de cita (`>`) y las líneas separadoras (`---`);
  - muestra los enlaces como texto y dirección, nunca como enlace, porque un fragmento podría traer *phishing*;
  - no confunde `2 * 3`, `max_retry_count` ni una cita dentro de código.
- Todo se pinta con elementos de Angular (`strong`, `em`, `code`), nunca como HTML. Una etiqueta `<img onerror>` en la respuesta se muestra como texto.
- Estilos en `assistant.css`. No hay textos nuevos de interfaz.
- **Pruebas:** 4 nuevas (3 de reglas y 1 del panel); `npm test -- --watch=false` da 267 pruebas, 0 fallos. `npm run build` e `npm run i18n:check` correctos. Capturas en los temas claro y oscuro contra la API simulada, revisadas.
