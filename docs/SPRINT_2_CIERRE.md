# VernuDesk — Cierre del Sprint 2

> **Sprint:** 2 — Gestión completa de tickets en el portal
> **Estado:** COMPLETADO (2026-12-22) — las ocho historias completadas y los seis criterios de aceptación con evidencia
> **Ubicación:** `docs/SPRINT_2_CIERRE.md` (antes `CURRENT_SPRINT.md`); el sprint operativo continúa en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md)
> **Última actualización:** 2026-12-22
> **Sprint anterior:** [Cierre del Sprint 1](SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](VERNUDESK_SPRINTS.md#sprint-2--gestión-completa-de-tickets-en-el-portal) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** un cliente crea un ticket y un agente lo atiende y lo resuelve desde el portal, sin acceso entre organizaciones.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Alcance de tickets (VD-012, confirmado por VD-039):** estados `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`; prioridades `LOW`, `MEDIUM`, `HIGH`; entidades `Ticket`, `TicketComment` y `TicketAttachment`; asignación manual a agentes de la misma organización; comentarios `PUBLIC` e `INTERNAL`; descargas autorizadas; el cliente solo gestiona sus propias solicitudes.
- **Fuera de este sprint (VD-039):** prioridad `URGENT`, tipos, categorías, etiquetas, equipos, códigos legibles por organización, relaciones entre tickets y estados en catálogo del diseño de datos v1.0. Cada uno necesitaría una aprobación expresa.
- Tablas en el esquema `tickets`, con `organization_id`, RLS (`ENABLE` y `FORCE`) y UUID v7 (VD-025 a VD-027). Toda operación empieza con `OrganizationAccess.require(organizationId, permiso)` (VD-S1-07); los permisos `tickets:*` y `ticket_comments:*` ya existen en la matriz v1 (ADR-0006).
- El módulo `tickets` depende solo de la API pública de `organizations` (`package-info.java`).
- **Interfaz (VD-044, 21-12-2026):** Angular Aria y Angular CDK para el comportamiento accesible y Tailwind CSS v4 sobre `brand-tokens.css` para los estilos; sin librerías de componentes con estilos. La adopción es `VD-S2-08`, añadida a este sprint y anterior a `VD-S2-07`.
- **Ajuste de planificación:** `TicketAttachment` se modela en VD-S2-05, junto con el ADR de almacenamiento (P-4), porque sus columnas dependen de esa decisión. VD-S2-01 modela `Ticket` y `TicketComment`.

## 2. Backlog del Sprint 2

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S2-01` | P0 | BD, BE | `Ticket` y `TicketComment` con migración, restricciones y RLS, acotados a `organization_id` | Sprint 1 ✔ | **Completado** (2026-12-18; `V6__tickets.sql`) |
| `VD-S2-02` | P0 | BE | Crear, listar y ver tickets por API con estados y prioridades de VD-012 | VD-S2-01 | **Completado** (2026-12-21; `TicketController`) |
| `VD-S2-03` | P0 | BE | Asignación manual a agentes de la misma organización y transiciones de estado autorizadas | VD-S2-02 | **Completado** (2026-12-21; VD-041) |
| `VD-S2-04` | P0 | BE | Comentarios `PUBLIC` e `INTERNAL` filtrados por rol y acceso al ticket | VD-S2-02 | **Completado** (2026-12-21; VD-042) |
| `VD-S2-05` | P0 | BD, BE, INFRA, DOC | `TicketAttachment`, subida y descarga autorizadas con límites; ADR de almacenamiento | VD-S2-02; P-4 ✔ | **Completado** (2026-12-21; ADR-0009, `V7`) |
| `VD-S2-06` | P0 | FE | Pantallas Angular para cliente (crear, ver, comentar) y agente (bandeja, asignar, cambiar estado, responder) | VD-S2-02 a VD-S2-04 | **Completado** (2026-12-21) |
| `VD-S2-07` | P1 | BE, FE | Paginación y filtros sencillos en los listados | VD-S2-02; VD-S2-08 | **Completado** (2026-12-22) |
| `VD-S2-08` | P1 | FE | Adoptar VD-044: instalar Angular Aria, Angular CDK y Tailwind CSS v4 sobre los tokens; migrar el CSS existente sin cambio visual y usar Aria en las pestañas del cuadro de respuesta, el selector de responsable y el menú de cuenta | VD-S2-06; VD-044 ✔ | **Completado** (2026-12-22) |

Las pantallas nuevas de VD-S2-06 siguen la regla de AGENTS.md: diseño con `ui-ux-pro-max`, animaciones con las *skills* de Emil Kowalski y auditoría con `web-design-guidelines`.

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-11 — alcance MVP del diseño de datos | Todo el sprint | Resuelto el 2026-12-18 (VD-039: rige VD-012) |
| P-4 — almacenamiento de objetos | VD-S2-05 | **Resuelto** el 2026-12-21 (VD-043, [ADR-0009](adr/0009-almacenamiento-de-adjuntos.md) aceptado) |
| P-16 — auditoría | Acciones sobre tickets | Abierto; sin módulo `audit` todavía |

## 4. Criterios de aceptación del sprint

- [x] Cliente A solo ve tickets propios en su organización. *(VD-S2-02: `customersListOnlyTheirOwnTicketsAndStaffListTheWholeOrganization`, `anotherCustomersTicketLooksLikeAMissingOne`; en la interfaz, el ticket de otra persona muestra «This ticket isn't available»)*
- [x] Agente ve tickets de su organización, nunca de otra. *(VD-S2-02: `staffNeverListAnotherOrganizationsTickets`, `nobodyReadsATicketOfAnotherOrganization`)*
- [x] Un cliente no puede ver notas internas, aunque conozca sus identificadores. *(VD-S2-04: la consulta del cliente excluye las notas internas y no existe lectura de un comentario por identificador; `customersSeeThePublicConversationAndStaffAlsoSeeInternalNotes`)*
- [x] Un agente no puede asignar a un usuario de otra organización. *(VD-S2-03: `onlyActiveStaffOfTheSameOrganizationCanBeAssigned`)*
- [x] Un archivo no puede descargarse sin autorización sobre el ticket. *(VD-S2-05: `anotherCustomersTicketLooksLikeAMissingOne`, `attachmentsOfInternalNotesAreHiddenFromCustomers`, `nobodyReachesTheAttachmentsOfAnotherOrganization`)*
- [x] Flujo completo creado → atendido → resuelto → cerrado desde la interfaz. *(VD-S2-06: recorrido en Chrome contra el backend local, 2026-12-21)*

**Demo:** dos organizaciones con clientes y tickets diferentes; recorrido completo con un agente.
**Riesgo a vigilar:** filtrado multiempresa en repositorios, IDOR y autorizaciones de adjuntos.

## 5. Definition of Done

- [x] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo. *(Backend: 214 pruebas; frontend: 173 pruebas en 21 archivos; evidencias por historia en esta página.)*
- [x] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos). *(`TicketApiIntegrationTests`, `TicketWorkflowIntegrationTests`, `TicketCommentIntegrationTests`, `TicketAttachmentIntegrationTests` y `TicketLifecycleTests`; otra organización y otro cliente en cada operación.)*
- [x] Migraciones Flyway versionadas, probadas desde BD vacía; RLS probado con el rol de aplicación. *(`V6` y `V7`; `TicketSchemaIntegrationTests`, `PostgreSqlIntegrationTests`.)*
- [x] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro. *(Siete módulos; `tickets` depende de las API públicas de `organizations` y `storage`.)*
- [x] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real. *(Última ejecución el 2026-12-22: build sin avisos, 472 kB iniciales.)*
- [x] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio. *(OpenAPI en los controladores; ADR-0009; VD-040 a VD-044.)*

## 6. Evidencias de VD-S2-01

**Modelo (`V6__tickets.sql`):** esquema `tickets` con `tickets.tickets` (solicitante y responsable como membresías, asunto, descripción, `status` y `priority` como `VARCHAR` + `CHECK`) y `tickets.ticket_comments` (autor como membresía, `visibility` `PUBLIC`/`INTERNAL`, cuerpo). Claves foráneas compuestas `(organization_id, …)` hacia las membresías y entre comentario y ticket; `UNIQUE (organization_id, id)` en ambas tablas; RLS con `ENABLE` y `FORCE`; índices para los tickets de un cliente, la cola por estado y las asignaciones de un agente. Entidades `Ticket` y `TicketComment` y sus repositorios en `tickets.internal`.

**Diferencias con el diseño de `docs/database/` (VD-039):** sin código legible, tipo, categoría, etiquetas ni equipo; estados como `CHECK` en lugar de catálogo; el solicitante es una membresía (`requester_membership_id`) en vez de un cliente externo, porque los clientes del MVP son miembros con rol `CUSTOMER`; sin `version` ni historial (`ticket_events`) hasta que una historia los necesite.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 136 pruebas, 0 fallos (10 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Valores por defecto y restricciones | `TicketSchemaIntegrationTests`: `aNewTicketStartsNewWithMediumPriorityAndAVersion7Id`, `statusPriorityAndTextAreValidated` | PASÓ | `NEW`, `MEDIUM`, UUID v7; rechaza `REOPENED`, `URGENT`, asunto vacío, descripción de más de 20 000 caracteres, visibilidad `PRIVATE` y cuerpo vacío |
| Referencias dentro de la organización | `theRequesterAndTheAssigneeMustBelongToTheTicketsOrganization`, `aCommentBelongsToATicketAndAnAuthorOfTheSameOrganization` | PASÓ | Solicitante, responsable (también al actualizar), ticket y autor de otra organización: rechazados por las claves compuestas |
| RLS con el rol de aplicación | `ticketsAndCommentsAreVisibleOnlyInTheirOrganizationsContext`, `anotherOrganizationsContextCanNeitherWriteNorChangeItsRows`, `theContextDoesNotOutliveItsTransaction` | PASÓ | Otra organización y sin contexto: 0 filas; inserción ajena rechazada por RLS; `UPDATE`/`DELETE` ajenos afectan 0 filas; el contexto no pasa a otra transacción |
| JPA bajo RLS | `TicketPersistenceIntegrationTests` (3) | PASÓ | Guardado y lectura con valores por defecto; comentarios ordenados por ticket; con el contexto de otra organización no se ve nada aunque se pida el `organization_id` ajeno |
| Esquemas, propietario y privilegios | `PostgreSqlIntegrationTests` (actualizada) | PASÓ | V1–V6 por el rol dueño; `tickets` del dueño, sin `TRUNCATE` ni `CREATE` para el rol de aplicación; RLS en todas las tablas de `organizations` (salvo el catálogo) y de `tickets` |
| Arranque local real | Backend `local` reiniciado sobre el volumen del responsable | PASÓ | Flyway aplicó `6 tickets`; `tickets.tickets` y `tickets.ticket_comments` con `rowsecurity = t` |

## 7. Evidencias de VD-S2-02

**API (`tickets.internal`):** `TicketController` y el servicio `Tickets`.
- `POST /api/organizations/{organizationId}/tickets` (`tickets:create`): el solicitante es siempre la membresía de la sesión; el ticket empieza `NEW` y sin asignar. Cualquier `requesterMembershipId`, `status` u `organizationId` del cuerpo se ignora.
- `GET /api/organizations/{organizationId}/tickets`: con `tickets:read_all` (personal) lista toda la organización; con `tickets:read_own` (clientes), solo los tickets propios. Ordena del más reciente al más antiguo y no incluye la descripción. Paginación y filtros desde VD-S2-07 (§13).
- `GET /api/organizations/{organizationId}/tickets/{ticketId}`: `tickets:read_all`, o `tickets:read_own` siendo el solicitante (ADR-0006 §4, regla 1). El ticket de otro cliente y el inexistente responden el mismo `404` («The ticket was not found.»), para evitar IDOR.
- Validación: asunto obligatorio de hasta 200 caracteres y descripción obligatoria de hasta 20 000. Ambos se guardan sin espacios en los extremos. Prioridad `LOW`/`MEDIUM`/`HIGH` (`URGENT` → `400`). Errores como `application/problem+json`.

**Contrato nuevo en `organizations`:** `OrganizationAccess.requireAny(organizationId, permiso, otros…)` autoriza si el rol tiene **al menos uno** de los permisos y deja la regla concreta al módulo dueño (`OrganizationMember.has`). Hacía falta porque leer tickets se autoriza con `read_all` **o** `read_own`. Encadenar dos `require` no sirve: el primer fallo marca la transacción para *rollback*. `require` mantiene su comportamiento y ahora delega en la misma comprobación. La matriz v1 no cambia.

**Prioridad al crear (VD-040, confirmada el 2026-12-21):** solo quien tiene `tickets:update` (el personal) elige la prioridad al crear un ticket. Un cliente que la envía recibe `403`, y sin ella el ticket se crea con `MEDIUM`.

**Fuera de esta historia:** los tickets referencian a las personas por membresía (`requesterMembershipId`, `assigneeMembershipId`), sin nombres. Mostrar nombres exigirá un contrato público en `organizations` cuando lo necesiten las pantallas (VD-S2-06). La auditoría de la creación sigue bloqueada por P-16.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 150 pruebas, 0 fallos (14 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Pruebas de la historia | `.\mvnw.cmd test -Dtest=TicketApiIntegrationTests,DatabaseOrganizationAccessIntegrationTests,ApplicationModulesTests,ApiDocumentationIntegrationTests` | PASÓ | 12 + 7 + 1 + 3 pruebas, 0 fallos |
| Creación | `customerCreatesATicketAsItsRequester`, `identifiersSentByTheClientAreIgnored`, `onlyMembersWithTicketsUpdateChooseThePriority` | PASÓ | Solicitante = sesión; `NEW`, `MEDIUM`, UUID v7; solicitante, estado y responsable del cuerpo ignorados; cliente con prioridad → `403` sin crear nada; agente con `HIGH` → `201` |
| Validación | `invalidTicketsAreRejected` | PASÓ | Asunto vacío o ausente, de 201 caracteres; descripción vacía o de 20 001; `URGENT`; JSON inválido → `400` problem+json, 0 filas |
| Listado por rol | `customersListOnlyTheirOwnTicketsAndStaffListTheWholeOrganization`, `staffNeverListAnotherOrganizationsTickets` | PASÓ | Cada cliente solo los suyos (más reciente primero, sin descripción); el agente, los 3 de su organización y ninguno de la otra; organización ajena → `404` |
| Permisos por organización | `permissionsAreNotCarriedAcrossOrganizations` | PASÓ | `OWNER` en Alpha y `CUSTOMER` en Beta: en Beta solo ve sus propios tickets y el de otro cliente da `404` |
| Lectura e IDOR | `requesterAndStaffReadTheTicket`, `anotherCustomersTicketLooksLikeAMissingOne`, `nobodyReadsATicketOfAnotherOrganization` | PASÓ | Solicitante y `ADMIN` lo leen; ticket de otro cliente = mismo `404` que uno inexistente; agente ajeno: `404` por ruta ajena y `404` de ticket por la propia |
| Sesión y CSRF | `requiresAnAuthenticatedSessionAndACsrfToken`, `nobodyCreatesTicketsInAnotherOrganization` | PASÓ | Sin sesión → `401`; `POST` sin CSRF → `403`; crear en organización ajena → `404` y 0 filas |
| Contrato `requireAny` | `requireAnyAcceptsAnyOneOfThePermissions`, `requireAnyDeniesWhenTheRoleHasNoneOfThePermissions` | PASÓ | Cliente (`read_own`) y agente (`read_all`) autorizados con el contexto RLS fijado; sin ninguno → `403` sin contexto; no miembro → `404`; sin transacción → `IllegalTransactionStateException` |
| OpenAPI | `ApiDocumentationIntegrationTests` (ampliada) | PASÓ | Rutas de tickets documentadas |

## 8. Evidencias de VD-S2-03

**Decisión aplicada (VD-041, confirmada el 2026-12-21):** `NEW` → `IN_PROGRESS` o `RESOLVED`; `IN_PROGRESS` → `RESOLVED`; `RESOLVED` → `IN_PROGRESS` (reabrir) o `CLOSED`. `CLOSED` es final para el estado, el responsable y la prioridad. Asignar no cambia el estado.

**API (`tickets.internal`):**
- `PUT /api/organizations/{organizationId}/tickets/{ticketId}/assignee` con `{"membershipId": …}` y `DELETE …/assignee` (`tickets:assign`). Solo se asigna a membresías `ACTIVE` con rol `AGENT`, `ADMIN` u `OWNER` de la misma organización. Un cliente, una membresía desactivada, una de otra organización o una inexistente reciben el mismo `400`, que no revela membresías ajenas.
- `PUT …/status` con `{"status": …}` (`tickets:update`): una transición fuera del ciclo de vida o un ticket cerrado responden `409`.
- `PUT …/priority` con `{"priority": …}` (`tickets:update`): es la consecuencia de VD-040 («el personal la ajusta después»).
- Pedir el valor actual no cambia nada y responde `200`. Cada cambio bloquea la fila del ticket (`findForUpdateByOrganizationIdAndId`, `SELECT … FOR UPDATE`), así que dos peticiones simultáneas se aplican una tras otra y la segunda ve el estado que dejó la primera.
- Las reglas del ciclo de vida están en la entidad (`Ticket.moveTo`, `assignTo`, `changePriority`) y en `TicketStatus.canMoveTo`.

**Contrato nuevo en `organizations`:** `OrganizationMemberships.findActive(organizationId, membershipId)` devuelve un `ActiveMembership` (membresía, usuario, organización, rol), sin email. No autoriza nada: se llama después de `OrganizationAccess.require`, en la misma transacción, y sin contexto RLS no encuentra nada. La regla de qué roles se pueden asignar vive en `tickets`.

**Pendiente:** la auditoría de asignaciones y cambios de estado sigue bloqueada por P-16. Tampoco hay historial (`ticket_events`) hasta que una historia lo necesite.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 172 pruebas, 0 fallos (22 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Ciclo de vida (unitarias) | `TicketLifecycleTests` (5) | PASÓ | Las 16 combinaciones de estados contra la tabla de VD-041; reapertura; transición rechazada sin efectos; ticket cerrado inmutable; asignar no cambia el estado |
| Asignación | `staffAssignToAnyActiveStaffMemberOfTheOrganizationWithoutChangingTheStatus`, `onlyActiveStaffOfTheSameOrganizationCanBeAssigned`, `assignmentRequiresAMembershipId` | PASÓ | `AGENT`, `ADMIN` y `OWNER` asignables; el estado sigue `NEW`; desasignar dos veces responde `200`; cliente, desactivada, de otra organización o inexistente → mismo `400` sin cambios; cuerpo sin `membershipId` → `400` |
| Transiciones | `staffTakeATicketFromNewToClosedAndCanReopenItWhileResolved`, `disallowedTransitionsAreRejectedAndChangeNothing`, `askingForTheCurrentStatusChangesNothing`, `unknownStatusesAreRejected` | PASÓ | Flujo completo con reapertura y `updatedAt` actualizado; `NEW→CLOSED`, `IN_PROGRESS→NEW` e `IN_PROGRESS→CLOSED` → `409`; mismo estado → `200`; `REOPENED` o minúsculas → `400` |
| Ticket cerrado | `aClosedTicketCannotBeChangedAnyMore` | PASÓ | Estado, asignar, desasignar y prioridad → `409` («A closed ticket cannot be changed.») sin cambios |
| Prioridad | `staffChangeThePriorityOfAnOpenTicket` | PASÓ | `HIGH` → `200`; `URGENT` o vacío → `400` |
| Autorización | `customersCannotAssignOrChangeTheirOwnTickets`, `staffCannotActOnAnotherOrganizationsTickets`, `requiresAnAuthenticatedSessionAndACsrfToken` | PASÓ | Cliente sobre su propio ticket → `403` en las cuatro acciones; `OWNER` ajeno → `404` por la ruta ajena y `404` de ticket por la propia, sin cambios; sin sesión → `401`; sin CSRF → `403` |
| Bloqueo de fila | `TicketPersistenceIntegrationTests.findForUpdateLocksTheTicketUntilTheTransactionEnds` | PASÓ | Con la fila bloqueada, un segundo `findForUpdate` agota `lock_timeout` (`PessimisticLockingFailureException`), las lecturas normales no esperan y el bloqueo termina con la transacción |
| Contrato `OrganizationMemberships` | `DatabaseOrganizationMembershipsIntegrationTests` (4) | PASÓ | Membresía activa encontrada; desactivada, de otra organización (también pidiéndola explícitamente) o sin contexto → vacío; sin transacción → `IllegalTransactionStateException` |
| Módulos | `ApplicationModulesTests` | PASÓ | `tickets` sigue usando solo la API pública de `organizations` |

## 9. Evidencias de VD-S2-04

**Decisión aplicada (VD-042, confirmada el 2026-12-21):** un ticket `CLOSED` solo admite notas internas. Comentar nunca cambia el estado.

**API (`tickets.internal`):** `TicketCommentController` y el servicio `TicketComments`.
- `POST /api/organizations/{organizationId}/tickets/{ticketId}/comments` con `{"body": …, "visibility": "PUBLIC" | "INTERNAL"}`. `PUBLIC` exige `ticket_comments:create_public` e `INTERNAL`, `ticket_comments:internal`. Además hay que poder leer el ticket (ADR-0006 §4, regla 1); si no, `404` igual que un ticket inexistente. La visibilidad es **obligatoria**, para que una nota interna nunca se publique por defecto. El autor es la membresía de la sesión.
- `GET …/comments`: exige poder leer el ticket. Ordena del más antiguo al más reciente, e incluye las notas internas solo con `ticket_comments:internal`. Sin ese permiso, la consulta filtra por `visibility = 'PUBLIC'` en la base de datos, así que la nota interna nunca llega a la respuesta. No hay lectura de un comentario por identificador.
- La regla de los tickets cerrados está en la entidad (`Ticket.comment`), que responde `409` a un comentario público. Crear un comentario toma un bloqueo compartido de la fila del ticket (`findForShareByOrganizationIdAndId`, `FOR SHARE`). Así, los comentarios no se esperan entre sí, pero un cierre simultáneo espera, y no puede colarse un comentario público en un ticket que se está cerrando.

**Pendiente:** el nombre del autor (contrato de nombres para VD-S2-06), los adjuntos en comentarios (VD-S2-05) y la auditoría (P-16).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 182 pruebas, 0 fallos (10 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Conversación por rol | `customersSeeThePublicConversationAndStaffAlsoSeeInternalNotes` | PASÓ | El cliente recibe solo los 2 comentarios públicos, y la respuesta no contiene ni el texto ni la palabra `INTERNAL`; el agente recibe los 3 en orden; cuerpo sin espacios en los extremos; autor = sesión |
| Notas internas | `customersCannotWriteInternalNotes` | PASÓ | Cliente con `INTERNAL` → `403` sin crear nada |
| Estado | `commentingNeverChangesTheStatus` | PASÓ | Responder en `NEW` y en `RESOLVED` no cambia el estado |
| Validación | `invalidCommentsAreRejected` | PASÓ | Sin visibilidad, `PRIVATE`, cuerpo vacío o ausente, 20 001 caracteres → `400`, 0 filas |
| Ticket cerrado | `aClosedTicketAcceptsInternalNotesOnly`, `TicketLifecycleTests.aClosedTicketRefusesPublicComments` | PASÓ | Público de cliente y de agente → `409`; nota interna → `201`; el cliente sigue viendo el historial público |
| IDOR entre clientes | `anotherCustomersTicketLooksLikeAMissingOne` | PASÓ | Leer o comentar el ticket de otro cliente → el mismo `404` que un ticket inexistente; no se crea nada |
| Otra organización | `nobodyReachesTheCommentsOfAnotherOrganization` | PASÓ | `OWNER` ajeno: `404` por la ruta ajena y `404` de ticket por la propia, público e interno; no se crea nada |
| Sesión y CSRF | `requiresAnAuthenticatedSessionAndACsrfToken` | PASÓ | Sin sesión → `401`; sin CSRF → `403` |
| Bloqueo compartido | `TicketPersistenceIntegrationTests.findForShareLetsCommentsProceedTogetherButMakesStatusChangesWait` | PASÓ | Con un `FOR SHARE` activo, otro `FOR SHARE` entra y un `FOR UPDATE` agota `lock_timeout` |
| Módulos | `ApplicationModulesTests` | PASÓ | Sin dependencias nuevas |

## 10. Evidencias de VD-S2-05

**Decisión aplicada (VD-043, [ADR-0009](adr/0009-almacenamiento-de-adjuntos.md)):** binarios en disco tras `ObjectStorage`, metadatos en `tickets.ticket_attachments`, 10 MB y 5 archivos por petición, PDF/PNG/JPEG/WebP/texto UTF-8, adjuntos del ticket permitidos.

**Módulo `storage` (nuevo, séptimo):**
- `ObjectStorage` (`newKey`, `put`, `open`) en el paquete raíz y `internal.FileSystemObjectStorage`, sin tablas y sin dependencias; `tickets` declara `storage` en `allowedDependencies`.
- Las claves son `{organizationId}/{uuid v7}`, generadas por el backend y validadas con un patrón estricto; la ruta resuelta nunca sale de la raíz.
- Escribe en un temporal y lo mueve de forma atómica. Dentro de una transacción, si esta se deshace, borra el archivo.
- La raíz es `VERNUDESK_STORAGE_ROOT` (por defecto `./data/storage`, ignorado por Git). En las pruebas, `target/test-storage` (registrado en `TestDatabase`).

**Migración `V7__ticket_attachments.sql`:**
- `tickets.ticket_attachments` con claves compuestas hacia el ticket, el comentario (mediante el nuevo `UNIQUE (organization_id, ticket_id, id)` de `ticket_comments`, que obliga a que el comentario sea del mismo ticket) y la membresía que sube el archivo.
- La clave de almacenamiento debe estar bajo el prefijo de su organización (`CHECK`).
- `content_type` en lista cerrada, tamaño de 1 a 10 485 760 bytes y SHA-256 de 32 bytes.
- RLS con `ENABLE`/`FORCE`.

**API (`tickets.internal`):** `TicketAttachmentController` y el servicio `TicketAttachments`.
- `POST /api/organizations/{organizationId}/tickets/{ticketId}/attachments` (*multipart*: `files`, `commentId` opcional; `ticket_attachments:upload`).
  - Sin comentario, el adjunto es del ticket y público. Con comentario, toma su visibilidad, y solo el autor del comentario puede adjuntar.
  - Valida **todos** los archivos antes de guardar ninguno.
  - El tipo se detecta por la firma del contenido y la extensión debe coincidir. Se rechazan el marcado (texto que empieza por `<`), el UTF-8 inválido y los bytes nulos.
  - El nombre se sanea: sin rutas, caracteres de control ni de formato invisibles, como `U+202E`, y con 255 caracteres como máximo.
  - En un ticket cerrado solo se aceptan adjuntos de notas internas (`409`).
- `GET …/attachments` lista los adjuntos, sin los de notas internas cuando falta `ticket_comments:internal`.
- `GET …/attachments/{attachmentId}/content` (`ticket_attachments:download`) envía el archivo en *streaming* desde el backend con:
  - `Content-Type` validado;
  - `Content-Disposition: attachment` con `filename` y `filename*` (RFC 6266);
  - `X-Content-Type-Options: nosniff`;
  - `Cache-Control: private, no-store`.
  - Un adjunto de nota interna para un cliente responde el mismo `404` que uno inexistente.
- Las respuestas nunca incluyen la clave de almacenamiento.

**Pendiente:** borrado de adjuntos y cuotas (fuera del MVP); antivirus (Sprint 6); adaptador S3 (P-9); reconciliación de archivos huérfanos; auditoría (P-16).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 208 pruebas, 0 fallos (26 nuevas); incluye `ApplicationModulesTests` y `DemoSeedIntegrationTests` |
| Validación de archivos (unitarias) | `AttachmentFileTests` (6) | PASÓ | Cinco tipos por firma; extensión que no coincide, HTML como `.pdf`, SVG, marcado con BOM, NUL, Latin-1 y binario → `400`; vacío → `400`; 10 MB + 1 → `413` y 10 MB exactos aceptados; nombres con `../`, `\`, `U+202E` y controles saneados; truncado a 255 conservando la extensión; SHA-256 conocido |
| Almacenamiento en disco (unitarias) | `FileSystemObjectStorageTests` (5) | PASÓ | Lectura de lo escrito, sin temporales sobrantes; clave UUID v7 bajo el prefijo; 8 claves maliciosas rechazadas al escribir y leer; objeto inexistente; borrado al deshacer la transacción y conservado al confirmarla |
| Esquema y RLS | `TicketAttachmentSchemaIntegrationTests` (5) | PASÓ | UUID v7; tipo, tamaño, nombre, SHA-256 y clave duplicada rechazados; clave fuera del prefijo de su organización rechazada; comentario de otro ticket, membresía y ticket de otra organización rechazados por las claves compuestas; otra organización y sin contexto: 0 filas; inserción ajena rechazada por RLS; `DELETE` ajeno: 0 filas |
| Subida y descarga | `theRequesterAttachesFilesToTheTicketAndStaffDownloadThem`, `nonAsciiFilenamesAreEncodedInTheDownloadHeader`, `pathsInTheFilenameAreRemoved` | PASÓ | Dos archivos del cliente; el agente descarga los bytes exactos con las cuatro cabeceras; SHA-256 guardado; la respuesta no contiene la clave; `filename*` codificado; `../../../etc/report.pdf` → `report.pdf` |
| Notas internas | `attachmentsOfInternalNotesAreHiddenFromCustomers`, `onlyTheAuthorAttachesFilesToAComment` | PASÓ | El cliente no ve en el listado el adjunto de la nota interna y al descargarlo recibe el mismo `404` que con uno inexistente; el agente lo descarga; nadie adjunta a un comentario ajeno, de otro ticket o inexistente (`404`, sin filas ni archivos) |
| Límites | `aRequestIsRefusedAsAWholeWhenAnyFileIsNotAllowed` | PASÓ | Válido + HTML disfrazado, SVG, vacío, 6 archivos o ninguno → `400`; 10 MB + 1 → `413`; sin filas ni archivos en disco; 5 archivos → `201` |
| Ticket cerrado | `aClosedTicketAcceptsFilesOnInternalNotesOnly` | PASÓ | Adjunto del ticket o de una respuesta pública → `409`; de una nota interna → `201` |
| IDOR y otra organización | `anotherCustomersTicketLooksLikeAMissingOne`, `nobodyReachesTheAttachmentsOfAnotherOrganization` | PASÓ | Subir, listar o descargar en el ticket de otro cliente → `404`; `OWNER` ajeno: `404` por la ruta ajena y `404` de ticket por la propia; sin archivos en su prefijo |
| Sesión y CSRF | `requiresAnAuthenticatedSessionAndACsrfToken` | PASÓ | Sin sesión → `401`; subida sin CSRF → `403` |
| Módulos y esquema | `ApplicationModulesTests`, `PostgreSqlIntegrationTests` | PASÓ | Siete módulos y `storage` sin dependencias; V1–V7 por el rol dueño; `ticket_attachments` del dueño, sin `TRUNCATE`, con RLS |

## 11. Evidencias de VD-S2-06

**Nombres para las pantallas (backend):**
- El contrato `organizations.OrganizationMemberships` gana `displayNames(organizationId, membershipIds)`. No autoriza nada: se llama después de `OrganizationAccess.require`. Devuelve los nombres de las membresías de esa organización, también de las desactivadas, y omite las de otras organizaciones y los identificadores desconocidos.
- `TicketSummary`, `TicketDetails`, `CommentDetails` y `AttachmentDetails` añaden `requesterName`, `assigneeName`, `authorName` y `uploaderName`. Las listas hacen una sola consulta de nombres. Nunca se exponen correos.
- `GET /api/organizations/{id}/members` añade `membershipId`, que es el identificador que espera `PUT …/tickets/{ticketId}/assignee`.

**Diseño:** tres prototipos clicables sobre la alternativa D ([`docs/design/tickets/index.html`](design/tickets/index.html)). El responsable eligió la disposición **1 · Page**, con el formulario de creación en página propia ([`direction-approved.md`](design/tickets/direction-approved.md)).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 209 pruebas, 0 fallos; `displayNames` con membresías propias, desactivadas, ajenas y desconocidas; nombres en las respuestas de tickets, comentarios y adjuntos; `membershipId` en miembros |
| Prototipos | Prueba de clics en Chrome sin interfaz (las tres disposiciones) | PASÓ | Abrir, cambiar estado, asignar, respuesta vacía, nota interna, cerrar con confirmación, formulario vacío y relleno, vista de cliente con ticket cerrado |

**Pantallas Angular (disposición Page):**
- Rutas del shell, con carga diferida: `tickets` (bandeja del personal, «Inbox», o «My requests» del cliente), `tickets/new` y `tickets/:ticketId`. La barra superior gana la acción «New ticket» o «New request» y las migas muestran el asunto del ticket abierto (`ShellCrumb`).
- `TicketsService` tipado para tickets, comentarios y adjuntos (todos los identificadores van codificados en la URL). Las reglas de estado y de archivos de `ticket-rules.ts` solo orientan: el backend sigue siendo la autoridad (409, 400 y 413).
- Ticket: conversación con la descripción y sus archivos, notas internas en ámbar solo para el personal, y columna de propiedades: pasos de estado guiados (VD-041) con confirmación en línea para cerrar, responsable («Assign to me»), prioridad y datos. El cliente ve «Handled by» y, con el ticket cerrado, un enlace a una solicitud nueva. Un `404` muestra «This ticket isn't available», igual para un ticket ajeno que para uno inexistente.
- Respuesta y nota interna en el mismo cuadro; un ticket cerrado solo admite notas internas (VD-042). Ctrl+Enter envía. El navegador pide confirmación si se sale de la página con una respuesta o un formulario a medio escribir.
- Formulario de creación: asunto y descripción obligatorios, prioridad solo para el personal (VD-040), archivos con las reglas de ADR-0009 y resumen de errores que recibe el foco.
- Animaciones: entrada de página, mensajes nuevos y confirmación de cierre, solo con `transform` y `opacity`; con movimiento reducido queda solo el fundido.
- Auditoría `web-design-guidelines`: corregidos los textos de ejemplo (terminan en «…»), los espacios no separables en tamaños («10 MB»), el aviso de cambios sin guardar, la sangría de la leyenda de prioridad y el destinatario de la respuesta cuando el solicitante es la propia cuenta. **No aplicados:** mayúsculas de título en botones y encabezados (la aplicación usa mayúscula inicial en todas sus vistas) y llevar el foco al primer campo con error (se lleva al resumen de errores, que enlaza cada campo).

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite frontend | `cd frontend && npm test -- --watch=false` | PASÓ | 20 archivos, 152 pruebas; servicio, reglas, bandeja, formulario, ticket de personal y de cliente, `404`, reintento, shell y navegación |
| Compilación | `cd frontend && npm run build` | PASÓ | Sin avisos; inicial 473 kB; trozos diferidos `ticket-page` 32 kB, `new-ticket-page` 10 kB, `tickets-page` 7 kB |
| Recorrido en la app real | Backend con perfil `local`, `ng serve` y datos de demostración; Chrome sin interfaz por DevTools | PASÓ | El cliente crea una solicitud desde el formulario; el agente se la asigna, la inicia, responde, la resuelve y la cierra con confirmación; el cliente la ve cerrada sin notas internas. Capturas claras, oscuras y móviles revisadas |

## 12. Evidencias de VD-S2-08

**Instalación:** `@angular/aria` y `@angular/cdk` 22.3.x; `tailwindcss`, `@tailwindcss/postcss` y `postcss` en desarrollo; PostCSS en `frontend/.postcssrc.json`. No cambian los comandos de arranque ni de prueba.

**Estilos:**
- [`styles.css`](../frontend/src/styles.css) ordena las capas (`theme`, `base`, `components`, `utilities`) y carga Tailwind sin *preflight*. [`base.css`](../frontend/src/styles/base.css) es el reset, ahora también para `textarea`. [`theme.css`](../frontend/src/styles/theme.css) declara un `@theme inline` que solo contiene alias de los tokens (`--*: initial`), la variante `dark` (`data-theme` o el sistema) y las duraciones de marca.
- Las piezas que se repiten son clases `vd-*` de la capa `components`, escritas con `@apply` en `frontend/src/styles/components/` (`controls`, `ui`, `shell`, `tickets`, `auth`, `illustration`). La maquetación de cada vista va en utilidades dentro de su plantilla. Se borraron `controls.css`, `shell.css`, `tickets.css` y los CSS de las páginas, del marco de acceso y de la ilustración: ningún componente tiene `styles` ni `styleUrl`.
- Cambios de nombre para no chocar con Tailwind ni entre sí, al dejar de estar encapsulados: `ring` → `ring-dot`, y las clases genéricas de la ilustración pasan a `vd-art__*`.

**Angular Aria:**
- Menús de cuenta y de organización del shell: `Menu`, `MenuItem`, `MenuTrigger`. Flechas, Inicio/Fin, Escape devuelve el foco y los temas son `menuitemradio`. Las organizaciones siguen siendo enlaces. El menú se cierra al elegir tema, como es habitual en un menú.
- Cuadro de respuesta: `ngToolbar` con dos botones conmutables (`aria-pressed`), con una sola parada de tabulación y flechas. **No** se usó `Tabs`: las dos opciones comparten la misma caja y no hay paneles. En un ticket cerrado, «Reply to customer» queda `aria-disabled` pero sigue siendo enfocable.
- Responsable y prioridad: componente `vd-select` ([`shared/select.ts`](../frontend/src/app/shared/select.ts)) con `Combobox` y `Listbox`, y la lista colocada por el *overlay* del CDK (*popover* en línea, mismo ancho que el activador). Se abre en la opción actual; Enter o clic eligen; Escape, Tab o un clic fuera cierran; el foco vuelve al activador. Si el servidor rechaza el cambio, se ve el valor anterior. Las opciones miden 44 px con puntero táctil.
- El rol de una invitación sigue siendo un `<select>` nativo dentro de su campo con etiqueta flotante (fuera del alcance de la tarea).

**Rendimiento:** el shell, Home, Members e Invitations pasan a cargarse bajo demanda, como los tickets. Con Aria en el shell el inicial llegaba a 550 kB; ahora es de 469 kB (antes de la tarea, 473 kB), dentro del presupuesto de 500 kB. El JS inicial baja de 440 a 388 kB y el CSS global sube de 34 a 81 kB (de 6 a 12 kB comprimido), porque absorbe los estilos que antes iban en el JS de cada componente.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite frontend | `cd frontend && npm test -- --watch=false` | PASÓ | 20 archivos, 155 pruebas; nuevas: teclado del menú de cuenta, barra del cuadro de respuesta y selector (ratón, flechas, Enter, Escape y foco) |
| Compilación | `cd frontend && npm run build` | PASÓ | Sin avisos; inicial 469 kB |
| Sin cambio visual | 55 capturas de referencia tomadas antes de migrar (anónimo, propietario, agente y cliente; claro, oscuro, móvil y tableta; menús, shell plegado, asistente, errores, confirmaciones), reloj fijo y comparación píxel a píxel tras cada paso | PASÓ | Idénticas salvo 2–4 px de suavizado en el texto del selector cerrado, que ahora pinta un `span` en vez del `select` nativo |
| Estados extra antes/después | `HEAD` servido en otro puerto y API simulada por DevTools: aceptación de invitación (cuenta nueva, existente, confirmar, carga), enlace emitido, filas pendientes y caducadas, confirmar revocación, selector de organizaciones vacío, cargas y errores, y *hover* de tarjetas, filas, botones y enlaces | PASÓ | 33 estados idénticos en las dos versiones |
| Teclado y ratón en Chrome | Recorridos con eventos reales de DevTools en los menús del shell y en el selector de prioridad y responsable | PASÓ | Sin errores de consola; la lista es un *popover* abierto con el ancho del activador |

## 13. Evidencias de VD-S2-07

**Decisiones del responsable (22-12-2026):** filtros de estado, responsable y búsqueda; páginas de 25 con el total; el personal empieza en «Open» (NEW + IN_PROGRESS) y el cliente ve siempre todas sus solicitudes. Del prototipo de tres direcciones ([`docs/design/tickets/filters/`](design/tickets/filters/index.html)) eligió la **A**: barra con búsqueda y desplegables.

**API:** `GET /api/organizations/{organizationId}/tickets` admite `status` (`ALL` por defecto, `OPEN`, `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`), `assignee` (`ANYONE` por defecto, `ME`, `UNASSIGNED`), `q` (asunto, sin distinguir mayúsculas, como mucho 200 caracteres; `%`, `_` y `\` se buscan tal cual), `page` (desde 0) y `size` (1–100, 25 por defecto). Responde `{ items, page, size, totalItems, totalPages }`, del más reciente al más antiguo y con el `id` como desempate. Un parámetro fuera de rango da `400` con un único mensaje. La autorización no cambia: el cliente solo recibe sus tickets, filtre como filtre; `ME` es la membresía de la cuenta en esa organización. Consulta con `JpaSpecificationExecutor` (`TicketListQuery`), apoyada en los índices de `V6`; sin migración nueva.

**Bandeja (Angular):**
- Búsqueda por asunto (espera 250 ms; `/` la enfoca y Escape la borra), desplegables «Status» y «Assignee» (este, solo para el personal) con `vd-select`, que gana un nombre visible dentro del activador y una segunda línea en las opciones, y «Clear filters» cuando algo no está en su valor por defecto.
- Los filtros y la página viven en la dirección (`?status=…&assignee=…&q=…&page=…`, páginas desde 1): recargar, compartir el enlace y «atrás» muestran la misma lista. Lo que la API rechazaría vuelve al valor por defecto, y una página posterior a la última lleva a la última. Escribir en la búsqueda reemplaza la entrada del historial.
- Paginación «1–25 of N» con anterior y siguiente, solo si hay más de una página. Mientras llega la siguiente, la tabla actual queda atenuada (`aria-busy`) en lugar de desaparecer; las filas nuevas entran con opacidad y 4 px de desplazamiento (sin movimiento con `prefers-reduced-motion`). Se anuncia el número de resultados a los lectores de pantalla y se resalta el texto buscado.
- Estados vacíos: «Nothing matches these filters» con «Clear filters»; «No open tickets» con «Show all tickets»; y los de siempre sin tickets.

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Integración de la API | `cd backend && ./mvnw test -Dtest=TicketApiIntegrationTests` | PASÓ | 17 pruebas; nuevas: páginas y totales, filtros de estado y responsable, búsqueda con comodines literales, cliente que solo filtra lo suyo, parámetros inválidos y otra organización con filtros (`404`) |
| Suite backend | `cd backend && ./mvnw test` | PASÓ | 214 pruebas, incluidas Modulith y RLS |
| Suite frontend | `cd frontend && npm test -- --watch=false` | PASÓ | 21 archivos, 173 pruebas; nuevas: reglas de los filtros, parámetros del servicio y la bandeja (dirección, filtros, búsqueda, páginas, página fuera de rango, carga sin salto, vacíos, atajo y Escape) |
| Compilación | `cd frontend && npm run build` | PASÓ | Sin avisos; inicial 472 kB |
| App local | Agente y cliente de demostración en Chrome: claro, oscuro, móvil y tableta; desplegables, búsqueda, sin resultados y página fuera de rango | PASÓ | Sin errores de consola |
| Auditoría | `web-design-guidelines` | PASÓ | Corregidos: `name` en la búsqueda y Escape que también cerraba los paneles del shell. No se aplica *Title Case* en botones, porque la marca usa mayúscula solo al inicio |

## 14. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-18 | Sprint 1 cerrado ([SPRINT_1_CIERRE.md](SPRINT_1_CIERRE.md)). P-11 resuelto (VD-039): rige VD-012. Sprint 2 iniciado; `TicketAttachment` se traslada a VD-S2-05 | Solo documentación | VD-S2-01 |
| 2026-12-18 | **VD-S2-01 completada:** `V6__tickets.sql`, entidades y repositorios de `tickets.internal`, pruebas de esquema, RLS y JPA; `PostgreSqlIntegrationTests` ampliada al esquema `tickets` | `.\mvnw.cmd test`: PASÓ (136 pruebas); V6 aplicada en el arranque local | VD-S2-02 |
| 2026-12-21 | **VD-S2-02 completada:** API de tickets (crear, listar, ver) en `tickets.internal`; `OrganizationAccess.requireAny`; prioridad al crear solo para el personal (VD-040) | `.\mvnw.cmd test`: PASÓ (150 pruebas, 14 nuevas) | VD-S2-03 |
| 2026-12-21 | **VD-S2-03 completada:** asignación, desasignación, estado y prioridad; ciclo de vida VD-041 en la entidad; bloqueo de fila; contrato `OrganizationMemberships` | `.\mvnw.cmd test`: PASÓ (172 pruebas, 22 nuevas) | VD-S2-04 |
| 2026-12-21 | **VD-S2-04 completada:** comentarios públicos e internos, filtrados por permiso en la consulta; tickets cerrados solo con notas internas (VD-042); bloqueo compartido al comentar | `.\mvnw.cmd test`: PASÓ (182 pruebas, 10 nuevas) | VD-S2-05 (ADR de P-4) |
| 2026-12-21 | Propuesta de ADR-0009 (almacenamiento de adjuntos, P-4): sistema de archivos tras la interfaz `ObjectStorage` del módulo `storage`, metadatos en `tickets.ticket_attachments`, límites y reglas de descarga | Solo documentación | Aprobación del responsable; después, VD-S2-05 |
| 2026-12-21 | ADR-0009 aceptado por el responsable (VD-043): opción A, 10 MB y 5 archivos, PDF/PNG/JPEG/WebP/texto, adjuntos del ticket permitidos. P-4 resuelto | Solo documentación | VD-S2-05 |
| 2026-12-21 | **VD-S2-05 completada:** módulo `storage` (`ObjectStorage` en disco), `V7__ticket_attachments.sql`, subida, listado y descarga autorizados con validación por contenido, límites y cabeceras seguras | `.\mvnw.cmd test`: PASÓ (208 pruebas, 26 nuevas); arranque local con V7 no ejecutado | VD-S2-06 |
| 2026-12-21 | VD-S2-06 (en curso): nombres en las respuestas (`OrganizationMemberships.displayNames`) y `membershipId` en miembros; tres prototipos de tickets; el responsable aprueba la disposición Page | `.\mvnw.cmd test`: PASÓ (209 pruebas); prueba de clics de los prototipos: PASÓ | Pantallas Angular de VD-S2-06 |
| 2026-12-21 | **VD-S2-06 completada:** pantallas Angular de tickets con la disposición Page (bandeja, creación y ticket con conversación, estado, responsable, prioridad, respuestas, notas internas y adjuntos); auditoría `web-design-guidelines` aplicada | `npm test -- --watch=false`: PASÓ (152 pruebas); `npm run build`: PASÓ; recorrido completo en la app local: PASÓ | VD-S2-07 |
| 2026-12-21 | VD-044 registrada a petición del responsable: Angular Aria, Angular CDK y Tailwind CSS v4 sobre los tokens de marca; `AGENTS.md` §5 actualizado; nueva tarea `VD-S2-08` antes de `VD-S2-07` | Solo documentación | VD-S2-08 |
| 2026-12-22 | **VD-S2-08 completada:** Tailwind CSS v4 sobre los tokens (sin *preflight*), todo el CSS de componentes migrado a utilidades y clases `vd-*` de la capa `components`; Aria en los menús del shell, la barra del cuadro de respuesta (`ngToolbar`) y `vd-select` (Combobox, Listbox y *overlay* del CDK); shell y páginas con carga diferida. Nota de implementación en VD-044 | `npm test -- --watch=false`: PASÓ (155 pruebas); `npm run build`: PASÓ (469 kB); 55 capturas de referencia idénticas; 33 estados extra idénticos a `HEAD` | VD-S2-07 |
| 2026-12-22 | **VD-S2-07 completada:** API de tickets paginada y filtrada (estado, responsable, asunto; 25 por página con el total); prototipo de tres direcciones y elección de la A por el responsable; bandeja con búsqueda, desplegables y paginación, filtros en la dirección; auditoría `web-design-guidelines` aplicada | `./mvnw test`: PASÓ (214 pruebas); `npm test -- --watch=false`: PASÓ (173 pruebas); `npm run build`: PASÓ (472 kB); recorrido en la app local: PASÓ | Cerrar el Sprint 2 |
| 2026-12-22 | Commit `56c6f72` de VD-S2-07. **Cierre del Sprint 2** pedido por el responsable: Definition of Done repasada, criterios marcados en VERNUDESK_SPRINTS.md y este documento movido a `docs/SPRINT_2_CIERRE.md` | Sin cambios de código desde la última batería: backend 214 pruebas y frontend 173 pruebas, PASÓ | Sprint 3 |

## 15. Cierre del Sprint 2 — 2026-12-22

- **Objetivo logrado:** Sí. Un cliente crea un ticket desde el portal y un agente lo atiende y lo resuelve (asignación, estados, respuestas, notas internas y adjuntos), sin acceso entre organizaciones.
- **Historias terminadas:** las ocho: VD-S2-01 a VD-S2-08 (seis P0 y dos P1; VD-S2-08 se añadió durante el sprint a petición del responsable).
- **Demo / evidencia:** con las cuentas de demostración, el cliente abre una solicitud con un adjunto; el agente la encuentra en la bandeja filtrada, se la asigna, responde, deja una nota interna, la resuelve y la cierra; el cliente ve la conversación pública y nunca la nota. Recorridos en Chrome contra el backend local registrados en las evidencias de VD-S2-06 y VD-S2-07. El aislamiento entre dos organizaciones se demuestra con las pruebas de integración, porque los datos de demostración tienen una sola organización.
- **Pruebas ejecutadas:**
  - `cd backend && ./mvnw test`: PASÓ (214 pruebas, 0 fallos; incluye RLS con el rol de aplicación, Spring Modulith y la carga de datos de demostración).
  - `cd frontend && npm run build`: PASÓ (sin avisos, 472 kB iniciales); `npm test -- --watch=false`: PASÓ (173 pruebas en 21 archivos).
- **ADR y decisiones:** [ADR-0009](adr/0009-almacenamiento-de-adjuntos.md) (almacenamiento de adjuntos, VD-043). Decisiones VD-040 (prioridad al crear), VD-041 (ciclo de vida y asignación), VD-042 (comentarios en tickets cerrados) y VD-044 (Angular Aria, CDK y Tailwind CSS).
- **Defectos y riesgos abiertos:**
  - Sin auditoría de las acciones sobre tickets (VD-029; P-16 sigue sin planificar).
  - Sin notificaciones: el cliente y el agente solo ven los cambios al abrir el portal (correo en Sprint 5, P-3).
  - Los adjuntos van al disco local (ADR-0009): falta decidir el almacenamiento y las copias de seguridad del despliegue (P-9) y no hay análisis antivirus.
  - La búsqueda por asunto usa `LIKE '%…%'` sin índice de texto; sirve para el volumen del MVP y habría que revisarla si crecen los tickets.
  - Los datos de demostración tienen una sola organización; la demo entre organizaciones depende de las pruebas o de crear otra con el operador.
  - Textos de la interfaz solo en inglés; `docs/VERNUDESK_CONTEXT.md` describe todavía el estado del Sprint 1.
- **Trabajo que pasa al siguiente sprint:** ninguna historia. Siguen como pendientes transversales P-16 (auditoría) y P-3 (correo).

## 16. Siguiente acción

Sprint 3 en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).
