# VernuDesk — Sprint actual

> **Sprint:** 2 — Gestión completa de tickets en el portal
> **Estado:** EN CURSO (iniciado el 2026-12-18)
> **Última actualización:** 2026-12-18
> **Sprint anterior:** [Cierre del Sprint 1](docs/SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-2--gestión-completa-de-tickets-en-el-portal) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** un cliente crea un ticket y un agente lo atiende y lo resuelve desde el portal, sin acceso entre organizaciones.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Alcance de tickets (VD-012, confirmado por VD-039):** estados `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`; prioridades `LOW`, `MEDIUM`, `HIGH`; entidades `Ticket`, `TicketComment` y `TicketAttachment`; asignación manual a agentes de la misma organización; comentarios `PUBLIC` e `INTERNAL`; descargas autorizadas; el cliente solo gestiona sus propias solicitudes.
- **Fuera de este sprint (VD-039):** prioridad `URGENT`, tipos, categorías, etiquetas, equipos, códigos legibles por organización, relaciones entre tickets y estados en catálogo del diseño de datos v1.0. Cada uno necesitaría una aprobación expresa.
- Tablas en el esquema `tickets`, con `organization_id`, RLS (`ENABLE` y `FORCE`) y UUID v7 (VD-025 a VD-027). Toda operación empieza con `OrganizationAccess.require(organizationId, permiso)` (VD-S1-07); los permisos `tickets:*` y `ticket_comments:*` ya existen en la matriz v1 (ADR-0006).
- El módulo `tickets` depende solo de la API pública de `organizations` (`package-info.java`).
- **Ajuste de planificación:** `TicketAttachment` se modela en VD-S2-05, junto con el ADR de almacenamiento (P-4), porque sus columnas dependen de esa decisión. VD-S2-01 modela `Ticket` y `TicketComment`.

## 2. Backlog del Sprint 2

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S2-01` | P0 | BD, BE | `Ticket` y `TicketComment` con migración, restricciones y RLS, acotados a `organization_id` | Sprint 1 ✔ | **Completado** (2026-12-18; `V6__tickets.sql`) |
| `VD-S2-02` | P0 | BE | Crear, listar y ver tickets por API con estados y prioridades de VD-012 | VD-S2-01 | Pendiente |
| `VD-S2-03` | P0 | BE | Asignación manual a agentes de la misma organización y transiciones de estado autorizadas | VD-S2-02 | Pendiente |
| `VD-S2-04` | P0 | BE | Comentarios `PUBLIC` e `INTERNAL` filtrados por rol y acceso al ticket | VD-S2-02 | Pendiente |
| `VD-S2-05` | P0 | BD, BE, INFRA, DOC | `TicketAttachment`, subida y descarga autorizadas con límites; ADR de almacenamiento | VD-S2-02; P-4 | Pendiente; P-4 abierto |
| `VD-S2-06` | P0 | FE | Pantallas Angular para cliente (crear, ver, comentar) y agente (bandeja, asignar, cambiar estado, responder) | VD-S2-02 a VD-S2-04 | Pendiente |
| `VD-S2-07` | P1 | BE, FE | Paginación y filtros sencillos en los listados | VD-S2-02 | Pendiente |

Las pantallas nuevas de VD-S2-06 siguen la regla de AGENTS.md: diseño con `ui-ux-pro-max`, animaciones con las *skills* de Emil Kowalski y auditoría con `web-design-guidelines`.

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-11 — alcance MVP del diseño de datos | Todo el sprint | Resuelto el 2026-12-18 (VD-039: rige VD-012) |
| P-4 — almacenamiento de objetos | VD-S2-05 | Abierto; se propondrá un ADR al llegar a la historia |
| P-16 — auditoría | Acciones sobre tickets | Abierto; sin módulo `audit` todavía |

## 4. Criterios de aceptación del sprint

- [ ] Cliente A solo ve tickets propios en su organización.
- [ ] Agente ve tickets de su organización, nunca de otra.
- [ ] Un cliente no puede ver notas internas, aunque conozca sus identificadores.
- [ ] Un agente no puede asignar a un usuario de otra organización.
- [ ] Un archivo no puede descargarse sin autorización sobre el ticket.
- [ ] Flujo completo creado → atendido → resuelto → cerrado desde la interfaz.

**Demo:** dos organizaciones con clientes y tickets diferentes; recorrido completo con un agente.
**Riesgo a vigilar:** filtrado multiempresa en repositorios, IDOR y autorizaciones de adjuntos.

## 5. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos).
- [ ] Migraciones Flyway versionadas, probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio.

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

## 7. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-18 | Sprint 1 cerrado ([SPRINT_1_CIERRE.md](docs/SPRINT_1_CIERRE.md)). P-11 resuelto (VD-039): rige VD-012. Sprint 2 iniciado; `TicketAttachment` se traslada a VD-S2-05 | Solo documentación | VD-S2-01 |
| 2026-12-18 | **VD-S2-01 completada:** `V6__tickets.sql`, entidades y repositorios de `tickets.internal`, pruebas de esquema, RLS y JPA; `PostgreSqlIntegrationTests` ampliada al esquema `tickets` | `.\mvnw.cmd test`: PASÓ (136 pruebas); V6 aplicada en el arranque local | VD-S2-02 |

## 8. Siguiente acción única

**VD-S2-02:** API para crear, listar y ver tickets (`/api/organizations/{organizationId}/tickets`) con `OrganizationAccess.require`: el cliente crea y ve solo los suyos (`tickets:create`, `tickets:read_own`) y el personal ve los de su organización (`tickets:read_all`), con pruebas negativas entre organizaciones y entre clientes.
