# VernuDesk — Plan de sprints para el desarrollo del MVP

> **Versión:** 0.3  
> **Fecha de referencia:** 9 de diciembre de 2026  
> **Estado:** **propuesto**, pendiente de ajustar a la duración real de las vacaciones y a la capacidad disponible  
> **Estado de implementación:** Sprint 0 completado el 2026-12-01; Sprint 1 el 2026-12-18; Sprint 2 el 2026-12-22; Sprints 3 y 4 el 2026-12-23; **Sprint 5 activo, EN CURSO**. Evidencia en [`SPRINT_0_CIERRE.md`](./SPRINT_0_CIERRE.md) a [`SPRINT_4_CIERRE.md`](./SPRINT_4_CIERRE.md) y en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).
> **Nombre comercial:** VernuDesk es **provisional**; no se presupone disponibilidad de marca  
> **Ubicación:** `docs/VERNUDESK_SPRINTS.md` (equivale a `SPRINTS.md`); rutas como `docs/adr/` son relativas a la raíz del repositorio.  
> **Cambio de stack:** Angular + TypeScript reemplaza React como frontend. No cambia la duración ni el alcance aprobado de los sprints.
> **Cambios v0.3:** el Sprint 1 incorpora la fundación de base de datos con RLS (`VD-S1-01`), el catálogo RBAC con roles de plataforma (`VD-S1-03`) y el Application Shell (`VD-S1-10`), y el rol `OWNER`, según las decisiones VD-021 a VD-031. El alcance del Sprint 0 no cambia. Los Sprints 2–5 quedan pendientes de reconciliar con el diseño de datos v1.0 (P-11).
> **Documentos relacionados:** [`VERNUDESK_CONTEXT.md`](./VERNUDESK_CONTEXT.md), [`VERNUDESK_DECISIONES_TECNICAS.md`](./VERNUDESK_DECISIONES_TECNICAS.md) y [`database/`](./database/README.md)

## 1. Propósito

Este documento convierte la visión de VernuDesk en un **backlog incremental y verificable**, pensado tanto para la persona que desarrolla el proyecto como para un agente de IA de programación.

**VernuDesk** es un SaaS B2B horizontal para gestionar solicitudes de clientes. El MVP comprende:

- Identidad global y **membresías por organización**; clientes invitados; roles `OWNER`, `ADMIN`, `AGENT` y `CUSTOMER` (VD-021) con RBAC por ámbito y roles de plataforma independientes (VD-022, VD-023).
- Aislamiento multiempresa con PostgreSQL compartido, esquemas por dominio y Row-Level Security (VD-025, VD-026).
- Tickets creados desde portal o por correo, con estados, prioridades, asignación manual, comentarios y adjuntos.
- Correo entrante **solo para crear tickets** y notificaciones salientes; las respuestas se gestionan en el portal.
- Artículos y PDF con visibilidad para clientes o interna.
- **Dos experiencias de IA** (clientes y agentes), sobre el mismo motor RAG y con recuperación autorizada y fuentes.
- Dashboard de indicadores básicos de tickets.

**Objetivo principal:** aprendizaje y portafolio; no priorizar funcionalidades propias de un producto comercial avanzado.

## 2. Reglas para planificar y ejecutar

### Duración y capacidad

- Propuesta: **sprints de 1–2 semanas**, ajustables. No hay fechas comprometidas porque no se ha establecido aún el período exacto de vacaciones ni la disponibilidad semanal.
- El plan tiene **Sprint 0 a Sprint 6**. Los sprints **0–5 corresponden a los Hitos 0–5** ya definidos; el **Sprint 6** es estabilización, seguridad y presentación, **sin nuevas funcionalidades**.
- Priorizar las historias **P0** antes de las **P1**. Las P1 que no sean esenciales pueden moverse sin ampliar el MVP.
- No contar una historia como completada sin una demostración funcional y pruebas ejecutadas; no basta con archivos generados.
- Mantener un registro simple de avances, bloqueos, decisiones y cambios al finalizar cada sprint.

### Decisiones técnicas vigentes

| Aspecto | Estado y dirección |
|---|---|
| Backend | **Confirmado:** Java + Spring Boot |
| Arquitectura | **Confirmado:** monolito modular, un único backend desplegable |
| Modularidad | **Base de diseño:** Spring Modulith y contratos públicos |
| Módulos | **Confirmado (VD-024):** `identity`, `organizations`, `tickets`, `knowledge`, `assistant`, `communications`, `audit`, `governance`, `storage`. **Implementados como paquetes vacíos:** los seis primeros |
| Frontend | **Confirmado:** Angular 22.3.0 + TypeScript (ADR-0002); librería de UI por decidir. Application Shell: alternativa D, sidebar colapsable, experiencia por rol, panel IA bajo demanda (VD-031) |
| Persistencia | **Confirmado:** PostgreSQL compartido, esquemas por dominio, RLS y UUID v7 (VD-025 a VD-027); pgvector para RAG. Referencia de modelo: [`database/`](./database/README.md) |
| IA | **Confirmado:** RAG para agentes y clientes; **base de diseño:** Spring AI |
| Seguridad | Spring Security, RBAC por ámbito, autorización siempre en backend, RLS como defensa en profundidad y auditoría de acciones relevantes (VD-029) |
| Asincronía | **Confirmado (VD-028):** persistencia, reintentos, idempotencia y Transactional Outbox |
| Autenticación web | **Recomendación pendiente de ratificación:** sesión + cookie segura + CSRF |
| Build / migraciones / pruebas | **Recomendados:** Maven, Flyway, JPA, JUnit y Testcontainers |
| Integraciones | Proveedores de IA, email, almacenamiento y hosting **pendientes** |

**Angular:** Angular 22.3.0 con Node 24.20.0 se fijaron al crear el esqueleto (ADR-0002). La librería de UI y la gestión de estado siguen sin decidir; no incluir una librería adicional sin justificación. La API REST y la autorización de Spring Boot se mantienen sin cambios.

**Áreas de trabajo:** cada historia lleva una etiqueta de área: **[BE]** backend Spring Boot, **[FE]** frontend Angular, **[BD]** base de datos (migraciones, RLS, esquemas), **[INFRA]** entorno, Compose, CI o despliegue, **[DOC]** documentación y ADR.

**Versiones objetivo discutidas:** Java 21 LTS (sustituida por Java 25 LTS el 2026-12-09, VD-034); Spring Boot 4.2.0; Spring Modulith 2.2.x; Spring AI 2.1.0. **Verificar coordenadas Maven, matrices de compatibilidad y arranque real en Sprint 0** antes de fijarlas. No inventar versiones ni suponer que la infraestructura ya existe.

### Fuera de alcance del MVP

SLA configurables, campos personalizados, roles personalizables, WhatsApp, correo bidireccional/hilos de respuesta, facturación, suscripciones, automatizaciones avanzadas, microservicios, Kafka, RabbitMQ, Kubernetes, agentes IA con acciones autónomas y analítica avanzada.

---

## 3. Vista general del roadmap

| Sprint | Hito relacionado | Objetivo verificable | Dependencia principal |
|---|---|---|---|
| **0 — Base técnica** | Hito 0 | La aplicación arranca, migra BD y verifica modularidad | Ninguna |
| **1 — Identidad y empresas** | Hito 1 (+ fundación de BD con RLS) | Una cuenta opera en dos organizaciones con roles distintos, sin acceso cruzado, con RLS activo | Sprint 0 |
| **2 — Tickets end-to-end** | Hito 2 | Un cliente crea un ticket y un agente lo resuelve desde el portal | Sprint 1 |
| **3 — Conocimiento** | Hito 3 | Artículos y PDF indexados por organización y visibilidad | Sprint 1; integración de storage |
| **4 — Asistentes RAG** | Hito 4 | Cliente y agente consultan solo fuentes autorizadas | Sprint 3 |
| **5 — Email e indicadores** | Hito 5 | Email crea un ticket una vez, notifica y muestra métricas básicas | Sprint 2 |
| **6 — Hardening y demo** | Cierre transversal | MVP desplegable, probado y documentado como portafolio | Sprints 0–5 |

**Ruta crítica:** 0 → 1 → 2 y 3 → 4 → 5/6. Se puede implementar la recepción de correo después de tickets aunque el RAG esté en pruebas; **no** iniciar RAG sin visibilidad documental y controles multiempresa funcionando.

## 4. Definición de terminado (DoD) común

Una historia o sprint se considera terminado únicamente cuando:

- [ ] Código integrado y compilación correcta; sin secretos en el repositorio.
- [ ] Reglas de negocio y autorizaciones implementadas **en backend**.
- [ ] Pruebas unitarias o de integración relevantes añadidas y ejecutadas, con resultados reportados.
- [ ] Si hay cambios persistentes, migración Flyway versionada y probada desde una base vacía.
- [ ] Si hay cambios de contratos, endpoints y errores básicos documentados.
- [ ] Si cambia una decisión importante, se crea o actualiza un ADR (`docs/adr/`).
- [ ] Se puede mostrar el flujo funcionando y existe un resumen breve de resultado, bloqueos y próximos pasos.
- [ ] Si la historia incluye Angular, se ejecutan las verificaciones frontend disponibles (compilación, pruebas y/o revisión de rutas), con resultado real documentado.
- [ ] No se introducen nuevas dependencias entre `*.internal.*` de distintos módulos; prueba de Spring Modulith satisfactoria.

**DoD adicional transversal:** ninguna nueva ruta de acceso a recursos empresariales se entrega sin pruebas de aislamiento de organización y permisos aplicables. Desde `VD-S1-01`, toda tabla empresarial nueva incluye `organization_id`, política RLS probada con el rol de aplicación y UUID v7 como clave principal.

---

## 5. Plan detallado por sprint

### Sprint 0 — Fundamentos y arquitectura ejecutable

**Objetivo:** tener un backend mínimo pero real, reproducible y verificable. **No implementar tickets ni IA todavía.** La creación de la aplicación Angular **no es un requisito de Sprint 0**: se aborda en Sprint 1 cuando corresponda a las pantallas de identidad.

**Historias y tareas**

- [x] **VD-S0-01 (P0):** verificar o crear `backend/`, `frontend/`, `docs/adr/`, `.github/` y archivos documentales según la estructura aprobada.
- [x] **VD-S0-02 (P0):** generar Spring Boot con Maven y Java 21; confirmar versiones compatibles con Spring Modulith (y Spring AI, sin integrarlo aún).
- [x] **VD-S0-03 (P0):** crear estructura `package-by-feature` para los seis módulos, con APIs públicas e implementaciones internas **mínimas**.

  **Alcance aplicado en Sprint 0:** el paquete raíz delimita la API pública y `internal` reserva las implementaciones privadas. Sin casos de uso todavía, no se añaden interfaces vacías ni implementaciones ficticias; los contratos Java concretos nacen con el primer consumidor.
- [x] **VD-S0-04 (P0):** preparar Docker Compose para PostgreSQL; configurar perfiles y variables sin publicar credenciales.
- [x] **VD-S0-05 (P0):** configurar Flyway y una migración inicial de prueba; validar inicio desde BD vacía.
- [x] **VD-S0-06 (P0):** añadir prueba `ApplicationModules.verify()` (o equivalente validado) y una prueba de integración con Testcontainers.
- [x] **VD-S0-07 (P1):** incluir endpoint técnico de salud, README con instrucciones y primer ADR con decisiones de arranque.

**Criterios de aceptación**

- [x] Otra persona puede clonar el repositorio y levantar BD y backend siguiendo el README.
  - [x] La migración se aplica correctamente desde cero y el backend inicia sin errores.
  - [x] Los tests de arquitectura e integración pasan; el reporte registra comandos y resultados reales.
  - [x] Ningún módulo importa clases internas de otro módulo.

**Demo:** `docker compose -f compose.yaml up -d`, ejecución del backend, comprobación de salud y tests en consola.  
**Riesgo a vigilar:** incompatibilidades entre versiones Spring y exceso de configuración prematura.  
**Entregables:** proyecto base, Compose, primer cambio Flyway, tests y ADR inicial.

**Nota posterior al cierre (09-12-2026):** el Sprint 0 se completó con el alcance aprobado entonces. La fundación de base de datos del diseño v1.0 (roles de BD, esquemas, contexto de tenant y RLS; «Hito 0» de [`database/IMPLEMENTATION_PLAN.md`](./database/IMPLEMENTATION_PLAN.md)) **no** formaba parte de ese alcance y se planifica en el Sprint 1 como `VD-S1-01`.

### Sprint 1 — Identidad global, organizaciones y autorización

**Estado:** COMPLETADO (2026-12-18). Cierre en [`SPRINT_1_CIERRE.md`](./SPRINT_1_CIERRE.md).

**Objetivo:** autenticar usuarios globales y comprobar acceso según su membresía activa y su rol, dentro del mismo backend, con aislamiento reforzado por RLS en PostgreSQL.

**Historias y tareas** (el número de cada historia coincide con su orden de ejecución recomendado; renumeradas el 2026-12-09, ver equivalencias abajo)

- [x] **VD-S1-01 (P0) [BD][INFRA][BE]:** *(Completada el 2026-12-09; ADR-0003.)* fundación de base de datos: esquemas por dominio para Sprint 1, rol propietario de migraciones y rol de aplicación sin `SUPERUSER`/`BYPASSRLS`, contexto de organización por transacción, mecanismo UUID v7 y prueba de RLS que demuestre aislamiento entre dos organizaciones. *(Nueva en v0.3; VD-025 a VD-027.)*
- [x] **VD-S1-02 (P0) [BD][BE]:** modelar `User`, `Organization`, `OrganizationMembership` y `OrganizationInvitation` con migraciones y constraints; roles `OWNER`, `ADMIN`, `AGENT`, `CUSTOMER` y un solo propietario activo por organización. *(Actualizada en v0.3: VD-021.)* *(Completada el 2026-12-09: migración `V3`, entidades JPA y ADR-0004.)*
- [x] **VD-S1-03 (P0) [BD][BE][DOC]:** catálogo RBAC de roles y permisos por ámbito (`PLATFORM`/`ORGANIZATION`), seeds versionados de los roles predefinidos y asignación de roles de plataforma; requiere matriz de permisos (P-13) y decidir el esquema RBAC (P-12). *(Nueva en v0.3; VD-022, VD-023.)* *(Completada el 2026-12-09: `V5__rbac_catalog.sql`, VD-036, ADR-0006.)*
- [x] **VD-S1-04 (P0) [BE]:** alta inicial de organizaciones por el operador de plataforma (VD-023): crear organización e invitar al primer propietario o administrador mediante un mecanismo privado (seed/CLI/admin interno simple, **sin** portal comercial). *(Completada el 2026-12-18: API interna del operador sin pantalla, `POST /api/platform/organizations` y `/{id}/first-admin-invitation`; VD-038, ADR-0008; resuelve P-5.)*
- [x] **VD-S1-05 (P0) [BE][DOC]:** implementar autenticación y cierre de sesión; resolver mediante ADR el uso de sesiones/CSRF u otra estrategia. *(Completada el 2026-12-09: sesión con cookie y CSRF, VD-033, ADR-0005.)*
- [x] **VD-S1-06 (P0) [BE]:** obtener organizaciones de la cuenta autenticada y su rol por organización; sin heredar permisos entre ellas. *(Completada el 2026-12-09: `GET /api/organizations`; evidencias en `CURRENT_SPRINT.md`.)*
- [x] **VD-S1-07 (P0) [BE][BD]:** validar membresía activa y permiso en cada petición de recursos empresariales; denegar acceso por defecto; fijar el contexto RLS de la organización validada. *(Completada el 2026-12-16: `OrganizationAccess.require(...)`, `GET /api/organizations/{id}` y `/members`.)*
- [x] **VD-S1-08 (P0) [BE]:** administrar invitaciones con token de un solo uso y expiración; vincular identidad existente o crear nueva. *(Completada el 2026-12-16: VD-037, ADR-0007; entrega del enlace provisional hasta el correo del Sprint 5.)*
- [x] **VD-S1-09 (P1) [FE]:** interfaz Angular mínima de login, elección de organización y aceptación de invitación. *(El esqueleto Angular 22.3.0 ya existe; ADR-0002. Implementada y verificada el 2026-12-16 según `docs/design/login_mockup.png`; ajustes visuales el 2026-12-18; aprobada por el responsable el 2026-12-18.)*
- [x] **VD-S1-10 (P1) [FE][DOC]:** Application Shell mínimo según VD-031 (alternativa D, sidebar colapsable, navegación adaptada al rol y espacio para el panel IA bajo demanda, sin funcionalidad IA). Descripción de la alternativa D en [`design/shell/direction-approved.md`](./design/shell/direction-approved.md) (P-17 resuelto el 2026-12-18). *(Nueva en v0.3; confirmada en el Sprint 1 el 2026-12-18 con las entradas Home, Members e Invitations; implementada el 2026-12-18 y aprobada por el responsable ese mismo día.)*

**Renumeración del 2026-12-09:** las historias se renumeraron para que el número indique el orden de ejecución. Los commits y documentos anteriores a esa fecha usan los números antiguos:

| Antes | Ahora | Historia |
|---|---|---|
| VD-S1-08 | VD-S1-01 | Fundación de base de datos con RLS |
| VD-S1-01 | VD-S1-02 | Modelo de identidad y organizaciones |
| VD-S1-09 | VD-S1-03 | Catálogo RBAC y roles de plataforma |
| VD-S1-06 | VD-S1-04 | Alta de organizaciones por el operador |
| VD-S1-02 | VD-S1-05 | Autenticación y cierre de sesión |
| VD-S1-03 | VD-S1-06 | Organizaciones y rol de la cuenta |
| VD-S1-04 | VD-S1-07 | Validación de membresía y contexto RLS |
| VD-S1-05 | VD-S1-08 | Invitaciones |
| VD-S1-07 | VD-S1-09 | UI Angular de login, organización e invitación |
| VD-S1-10 | VD-S1-10 | Application Shell |

**Fuera de este sprint salvo confirmación (P-11):** equipos de soporte, clientes y empresas externas, transferencia de propiedad, feature flags, perfiles extendidos, sesiones/dispositivos persistentes y módulo `audit` (P-16).

**Criterios de aceptación**

- [x] Una misma cuenta es `AGENT` en Organización A y `CUSTOMER` en Organización B.
- [x] La cuenta no accede a Organización C, a la que no pertenece.
- [x] La invitación válida crea membresía; la expirada o usada se rechaza.
- [x] Desactivar membresía retira acceso sin borrar la cuenta global.
- [x] Se verifica protección CSRF si se eligen cookies de sesión.
- [x] Una organización no puede tener dos propietarios activos.
- [x] Con el rol de aplicación, RLS impide leer o escribir filas de otra organización y no devuelve filas sin contexto de organización.
- [x] Un rol de plataforma no concede acceso a datos privados de ninguna organización.

**Demo:** iniciar sesión, cambiar organización activa y evidenciar respuesta denegada al consultar una empresa ajena; ejecutar la prueba de RLS.  
**Riesgo a vigilar:** confundir identidad global con permisos globales; probar RLS como superusuario; ampliar el sprint con el catálogo completo de tablas.  
**Entregables:** fundación de BD con RLS, identidad, membresías, catálogo RBAC, invitaciones, contexto de organización y pruebas de aislamiento.

**Cerrado el 2026-12-18:** objetivo logrado; cierre y evidencias en [`SPRINT_1_CIERRE.md`](./SPRINT_1_CIERRE.md).

### Sprint 2 — Gestión completa de tickets en el portal

**Objetivo:** ejecutar el flujo principal de soporte: cliente solicita, agente atiende y resuelve.

**Áreas:** [BD] 01 · [BE] 01–05, 07 · [FE] 06 · [INFRA] 05 (storage) · [DOC] ADR de storage.  
**Alcance (VD-039, P-11 resuelto el 2026-12-18):** rige VD-012, descrito abajo. Las propuestas del diseño de datos v1.0 (prioridad `URGENT`, tipos, equipos, categorías, etiquetas, relaciones y códigos legibles por organización) quedan como evolución posterior, cada una con aprobación expresa. Las nuevas tablas usan esquema `tickets`, RLS y UUID v7 (VD-025 a VD-027); los adjuntos dependen del módulo `storage` (VD-024).

**Historias y tareas**

- [x] **VD-S2-01 (P0):** modelar `Ticket`, `TicketComment`, `TicketAttachment` y sus relaciones acotadas a `organization_id`. *(Ajuste del 2026-12-18: `TicketAttachment` se modela en VD-S2-05 junto con el ADR de almacenamiento, porque sus columnas dependen de P-4.)* *(Completada el 2026-12-18: `V6__tickets.sql`, entidades `Ticket` y `TicketComment`, pruebas de RLS y de claves compuestas.)*
- [x] **VD-S2-02 (P0):** crear/listar/ver tickets por API, con `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED` y prioridad `LOW`, `MEDIUM`, `HIGH`. *(Completada el 2026-12-21: `/api/organizations/{id}/tickets[/{ticketId}]`, `OrganizationAccess.requireAny`, pruebas negativas entre organizaciones y entre clientes.)*
- [x] **VD-S2-03 (P0):** asignación manual a agentes de la misma organización y transiciones de estado autorizadas. *(Completada el 2026-12-21: `PUT`/`DELETE …/assignee`, `PUT …/status` y `PUT …/priority`; ciclo de vida VD-041; contrato `OrganizationMemberships`.)*
- [x] **VD-S2-04 (P0):** comentarios `PUBLIC` e `INTERNAL`, filtrados según rol y acceso al ticket. *(Completada el 2026-12-21: `GET`/`POST …/tickets/{ticketId}/comments`; VD-042.)*
- [x] **VD-S2-05 (P0):** subida/descarga autorizada de adjuntos con límites y almacenamiento privado; elegir la estrategia mínima de storage por ADR. *(Completada el 2026-12-21: ADR-0009/VD-043, módulo `storage`, `V7__ticket_attachments.sql`, `…/tickets/{ticketId}/attachments`.)*
- [x] **VD-S2-06 (P0):** pantallas mínimas en **Angular** para cliente (crear, ver, comentar) y agente (bandeja, asignar, cambiar estado, responder), consumiendo la API mediante servicios tipados. *(Completada el 2026-12-21: disposición Page ([`docs/design/tickets/direction-approved.md`](design/tickets/direction-approved.md)), rutas `tickets`, `tickets/new` y `tickets/:ticketId`, `TicketsService`.)*
- [x] **VD-S2-07 (P1):** paginación y filtros sencillos en listados; evitar sobrecarga de consultas. *(Completada el 2026-12-22: API con `status`, `assignee`, `q`, `page` y `size`, 25 por página con el total; bandeja con búsqueda, desplegables y paginación, filtros en la dirección; el personal empieza en tickets abiertos.)*
- [x] **VD-S2-08 (P1):** adoptar VD-044 en el frontend: Angular Aria y Angular CDK para el comportamiento accesible y Tailwind CSS v4 sobre los tokens de marca, migrando el CSS existente sin cambio visual. *(Añadida el 2026-12-21 a petición del responsable; va antes de VD-S2-07.)* *(Completada el 2026-12-22: Tailwind sobre los tokens sin *preflight*, CSS de componentes migrado sin cambio visual, menús del shell con Aria, barra del cuadro de respuesta con `ngToolbar` y `vd-select` con Combobox, Listbox y el *overlay* del CDK.)*

**Criterios de aceptación**

- [x] Cliente A solo ve tickets propios en su organización.
- [x] Agente ve tickets de su organización, nunca de otra.
- [x] Un cliente no puede ver notas internas, aunque conozca sus identificadores.
- [x] Un agente no puede asignar a un usuario de otra organización.
- [x] Un archivo no puede descargarse sin autorización sobre el ticket.
- [x] Flujo completo creado → atendido → resuelto → cerrado desde la interfaz.

**Demo:** dos organizaciones con clientes y tickets diferentes; recorrido completo con un agente.  
**Riesgo a vigilar:** filtrado multiempresa en repositorios, IDOR y autorizaciones de adjuntos.  
**Entregables:** núcleo funcional de tickets y pruebas de permisos.

**Cerrado el 2026-12-22:** objetivo logrado; cierre y evidencias en [`SPRINT_2_CIERRE.md`](./SPRINT_2_CIERRE.md).

### Sprint 3 — Base de conocimientos por organización

**Objetivo:** permitir gestionar artículos y PDFs de forma segura, y dejar la información lista para recuperación vectorial.

**Áreas:** [BD] 01, 05 · [BE] 02–06 · [FE] 07 · [INFRA] pgvector en Compose y Testcontainers (hoy no instalado).  
**Alcance (VD-039, P-11 resuelto el 2026-12-18):** rige VD-015 (`KnowledgeDocument`, `DocumentChunk`, visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL`). La visibilidad `TEAM_RESTRICTED`, las versiones, las traducciones y las colecciones del diseño de datos v1.0 quedan como evolución posterior, cada una con aprobación expresa. El procesamiento asíncrono sigue VD-028 (jobs persistentes, reintentos). La indexación depende de P-2 (proveedor de embeddings) y P-15 (pgvector).

**Historias y tareas**

- [x] **VD-S3-01 (P0):** modelar `KnowledgeDocument` y `DocumentChunk`, con organización, fuente, estado de indexación y visibilidad. *Hecho el 2026-12-22 con `V8__knowledge.sql` (esquema `knowledge` con RLS) y las entidades de `knowledge.internal`; los vectores pasan a VD-S3-05, en su propia tabla, a la espera de P-2 y P-15.*
- [x] **VD-S3-02 (P0):** CRUD mínimo de artículos y carga de PDF para administradores de la organización. *Hecho el 2026-12-22: API de gestión para `knowledge:manage`, PDF de hasta 20 MB, borrado definitivo y reemplazo del archivo (VD-045).*
- [x] **VD-S3-03 (P0):** implementar visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL`. *Hecho el 2026-12-22: listado, lectura y descarga filtrados por permiso, visibilidad y publicación; los borradores solo para `knowledge:manage`.*
- [x] **VD-S3-04 (P0):** extracción de texto PDF con controles de tipo, tamaño, cantidad de páginas y fallos de procesamiento. *Hecho el 2026-12-22 (ADR-0010, VD-046): cola persistente, extracción con PDFBox y límites, reintentos y fragmentación en `knowledge_chunks`; los embeddings quedan para VD-S3-05.*
- [x] **VD-S3-05 (P0):** fragmentación e indexación de documentos en pgvector con metadatos para filtrar organización y visibilidad. *Hecho el 2026-12-22 (ADR-0011, VD-047): pgvector 0.8.7, `V10` con vectores de 768 dimensiones bajo RLS (la organización y la visibilidad se leen del fragmento y de su documento) y embeddings de Gemini en su nivel gratuito; falta probarlo con una clave real.*
- [x] **VD-S3-06 (P0):** reindexación o reemplazo al modificar documento; eliminación segura de fragmentos al eliminar o despublicar. *Hecho el 2026-12-22 (VD-048): un cambio de título, texto o archivo borra los fragmentos en la misma transacción; despublicar los conserva, pero la búsqueda interna `ChunkSearch` solo devuelve fragmentos de documentos publicados y visibles para quien busca.*
- [x] **VD-S3-07 (P1):** interfaz Angular simple de biblioteca y estado de indexación; trabajo asíncrono interno sin nuevo servicio desplegable. *Disposición Page elegida el 2026-12-23 ([`design/knowledge/direction-approved.md`](./design/knowledge/direction-approved.md)).*

**Criterios de aceptación**

- [x] Un cliente solo consulta artículos/PDF marcados como compartidos de su organización.
- [x] Los fragmentos de A no aparecen en búsquedas autorizadas para B.
- [x] El documento actualizado o retirado no conserva fragmentos consultables obsoletos.
- [x] PDF inválido o demasiado grande produce error controlado sin comprometer el proceso.
- [x] Cada resultado vectorial conserva referencia a documento y fragmento origen.

**Demo:** cargar artículos y PDFs para dos organizaciones, indexar y mostrar recuperación filtrada.  
**Riesgo a vigilar:** costo de embeddings, documentos hostiles y fragmentos desactualizados.  
**Entregables:** biblioteca, pipeline de ingesta, pgvector y tests de visibilidad.

**Cerrado el 2026-12-23:** objetivo logrado; cierre y evidencias en [`SPRINT_3_CIERRE.md`](./SPRINT_3_CIERRE.md). Los criterios se demuestran con pruebas; la indexación con una clave real de Gemini y la demo de recuperación filtrada no se ejecutaron y pasan al Sprint 4.

### Sprint 4 — Asistentes IA con RAG autorizado

**Objetivo:** responder preguntas usando el conocimiento permitido, con fuentes; no permitir acciones autónomas.

**Áreas:** [BE] 02–07 · [FE] 08 (contenido del panel IA bajo demanda de VD-031) · [DOC] 01 (ADR de proveedor).  
**Alcance (VD-039, P-11 resuelto el 2026-12-18):** el MVP no exige persistir conversaciones completas; las conversaciones persistentes, los prompts versionados y las trazas de ejecución del diseño de datos v1.0 necesitan aprobación expresa. **Proveedor (VD-047, ADR-0011):** solo niveles gratuitos de Google Gemini; `VD-S4-01` concreta el modelo Flash, los límites de consumo y los datos que se registran.

**Historias y tareas**

- [x] **VD-S4-01 (P0):** seleccionar proveedor/modelos de chat y embeddings, límites de consumo y datos; registrar ADR. *Completada el 2026-12-23: VD-050, [ADR-0013](./adr/0013-modelo-de-chat-limites-y-registros-del-asistente.md).*
- [x] **VD-S4-02 (P0):** integrar Spring AI dentro de `assistant` a través de contratos de `knowledge` y `organizations`. *Completada el 2026-12-23: `knowledge.KnowledgeSearch` y el modelo de chat de ADR-0013 en `assistant.internal`.*
- [x] **VD-S4-03 (P0):** resolver contexto (`organization_id`, identidad, rol) del servidor antes de recuperar documentos. *Completada el 2026-12-23: `AssistantContexts` y los límites de ADR-0013 (`AssistantLimits`).*
- [x] **VD-S4-04 (P0):** responder a clientes usando exclusivamente documentos `SHARED_WITH_CUSTOMERS` de su organización. *Completada el 2026-12-23: `POST …/assistant/questions` (`AssistantAnswers`, `AssistantPrompts`, `AssistantUsage`).*
- [x] **VD-S4-05 (P0):** responder a agentes usando documentos compartidos e internos de su organización. *Completada el 2026-12-23, con el mismo código que `VD-S4-04`.*
- [x] **VD-S4-06 (P0):** devolver referencias verificables y un mensaje de falta de evidencia cuando el contexto no sustente una respuesta. *Completada el 2026-12-23: umbral de distancia provisional, `NO_EVIDENCE` y citas verificadas (`Citations`).*
- [x] **VD-S4-07 (P0):** pruebas de fuga entre empresas, acceso interno y contenido de PDF con intentos de *prompt injection*. *Completada el 2026-12-23: `AssistantSecurityIntegrationTests`, regla de arquitectura e inventario de amenazas en [`SPRINT_4_CIERRE.md`](./SPRINT_4_CIERRE.md).*
- [x] **VD-S4-09 (P1):** interfaz en inglés y español con `@angular/localize`, selector de idioma y formatos por idioma (VD-049, [ADR-0012](./adr/0012-idiomas-de-la-interfaz.md)); se hace antes de `VD-S4-08`. *Completada el 2026-12-23.*
- [x] **VD-S4-08 (P1):** interfaz Angular mínima de consulta para clientes y agentes; registrar métricas de coste/latencia sin guardar contenido sensible innecesario. *Completada el 2026-12-23: panel con la disposición Evidence, validado con el backend y Gemini reales; las métricas las registra el backend desde VD-S4-05.*

**Criterios de aceptación**

- [x] Pregunta del cliente no recupera documentos internos de su empresa.
- [x] Ningún rol recupera documentos de otra organización.
- [x] Las citas corresponden a documentos/fragments realmente recuperados y autorizados.
- [x] Ante ausencia de contexto, el asistente no inventa una resolución.
- [x] La IA no cierra ni asigna tickets ni ejecuta operaciones de negocio.

**Demo:** misma consulta con cuenta cliente y agente, distinta disponibilidad de fuentes; consulta desde otra empresa sin fuga.  
**Riesgo a vigilar:** recuperación insegura, alucinaciones y costos de invocación.  
**Entregables:** motor RAG, dos vistas de asistente y pruebas de autorización.

**Cerrado el 2026-12-23:** objetivo logrado; cierre y evidencias en [`SPRINT_4_CIERRE.md`](./SPRINT_4_CIERRE.md). Los criterios se demuestran con pruebas y la demo cliente frente a personal se hizo con Gemini real; la demo «desde otra empresa, sin fuga» no se hizo con datos reales (la demo local tiene una sola organización) y pasa al Sprint 6 junto con la calibración del umbral y los límites reales del nivel gratuito.

### Sprint 5 — Email y métricas básicas

**Objetivo:** completar los canales acordados y cerrar el flujo funcional del MVP.

**Áreas:** [BE] 02–06, 08 · [BD] outbox e idempotencia · [FE] 07 · [INFRA] proveedor de correo · [DOC] 01 (ADR).  
**Nota:** las notificaciones siguen VD-028 (Transactional Outbox, reintentos, idempotencia). El diseño de datos v1.0 añade múltiples bandejas, preferencias, plantillas versionadas, centro in-app y resúmenes; su inclusión en el MVP está pendiente (P-11).

**Historias y tareas**

- [ ] **VD-S5-01 (P0):** elegir proveedor de email con recepción vía webhook y envío saliente; documentar ADR y costes.
- [ ] **VD-S5-02 (P0):** asociar bandeja/dirección receptora a la organización y validar autenticidad del webhook.
- [ ] **VD-S5-03 (P0):** crear ticket desde correo **solo si el remitente es cliente autorizado** de la organización correspondiente.
- [ ] **VD-S5-04 (P0):** impedir duplicados de recepción mediante identificador estable del evento/mensaje e idempotencia.
- [ ] **VD-S5-05 (P0):** emitir notificaciones por creación/asignación/cambio de estado según reglas mínimas; reintentos seguros sin doble envío intencional.
- [ ] **VD-S5-06 (P0):** indicar en los correos que las respuestas se hacen en el portal; **no** procesar respuestas de hilos como comentarios.
- [ ] **VD-S5-07 (P0):** mostrar en Angular métricas básicas por organización (abiertos, resueltos, cerrados y distribución por prioridad).
- [ ] **VD-S5-08 (P1):** pruebas de errores del proveedor y observabilidad de entregas fallidas.
- [x] **VD-S5-09 (P1):** calibrar el umbral de distancia del asistente con datos de demostración y Gemini real, y registrar las distancias sin contenido. *Añadida el 2026-12-23 a petición del responsable, antes del correo; completada el mismo día (0,36; notas de ADR-0013).*
- [x] **VD-S5-10 (P1):** datos de demostración con una segunda organización y una biblioteca de artículos en las dos. *Añadida y completada el 2026-12-23.*
- [x] **VD-S5-11 (P1):** mostrar el Markdown de las respuestas del asistente (encabezados, negrita, cursiva y código) sin insertar HTML. *Añadida y completada el 2026-12-23.*
- [x] **VD-S5-12 (P1):** conversación del asistente: saludos y mensajes sin fuentes, y seguimiento de las preguntas anteriores. *Añadida el 2026-12-23. [ADR-0014](./adr/0014-conversacion-del-asistente.md) aceptado el 2026-12-24 (VD-051); completada el 2026-12-24 con el hilo de evidencia bajo cada respuesta ([`design/assistant-thread/direction-approved.md`](./design/assistant-thread/direction-approved.md)).*
- [x] **VD-S5-13 (P1):** historial de conversaciones del asistente. *Añadida el 2026-12-24. [ADR-0015](./adr/0015-historial-de-conversaciones-del-asistente.md) aceptado (VD-052). El responsable eligió la lista dentro del panel y hacerla antes del correo ([`design/assistant-history/direction-approved.md`](./design/assistant-history/direction-approved.md)). Completada el 2026-12-24, con la purga provisional pendiente de P-18.*

**Criterios de aceptación**

- [ ] Un mensaje válido dirigido a bandeja de A crea **un solo ticket en A** aunque el webhook se repita.
- [ ] Un remitente no autorizado es rechazado o puesto en cuarentena según política definida; nunca crea acceso implícito.
- [ ] La manipulación del campo de destinatario no permite crear tickets en otra organización.
- [ ] El cliente recibe una notificación y continúa conversación en el portal.
- [ ] Dashboard muestra exclusivamente métricas de la organización activa.

**Demo:** enviar email de prueba, mostrar ticket y notificación, reprocesar evento y demostrar que no se duplica.  
**Riesgo a vigilar:** autenticidad del webhook, mapeo erróneo de bandejas y duplicidad.  
**Entregables:** correo entrante/saliente, registros de idempotencia y dashboard básico.

### Sprint 6 — Estabilización, seguridad y portafolio

**Objetivo:** preparar una demostración reproducible y confiable **sin agregar nuevas funciones**.

**Áreas:** [BE] 01–02 · [INFRA] 02–03 · [DOC] 05 · [FE] 06. Incluir en la batería de pruebas la verificación de RLS con el rol de aplicación. Gobierno de datos, retención y backups/PITR del diseño v1.0 quedan fuera hasta confirmar alcance (P-11).

**Historias y tareas**

- [ ] **VD-S6-01 (P0):** ejecutar batería de pruebas multiempresa, roles, documentos, RAG y correo; corregir defectos.
- [ ] **VD-S6-02 (P0):** endurecer configuración (secretos, CORS/CSRF según despliegue, cookies, validación de archivos, límites de consulta).
- [ ] **VD-S6-03 (P0):** desplegar demo en un entorno definido, con configuración reproducible y credenciales de prueba no privilegiadas.
- [ ] **VD-S6-04 (P0):** preparar datos ficticios de dos empresas y guion de demo de extremo a extremo.
- [ ] **VD-S6-05 (P0):** actualizar README, arquitectura, ADR, variables de entorno de ejemplo y comandos de test.
- [ ] **VD-S6-06 (P1):** pulir UX mínima, logs, métricas técnicas y capturas de pantalla para portafolio.

**Criterios de aceptación**

- [ ] Deploy reproducible sin secretos expuestos ni datos reales.
- [ ] Suite de tests y verificación modular ejecutadas con resultados registrados.
- [ ] Demo muestra login, cambio de empresa, ticket, PDF/artículo, consulta RAG, correo y métricas.
- [ ] Una prueba negativa demuestra que cliente/empresa no pueden ver información ajena.
- [ ] Documentación describe limitaciones conocidas y decisiones pendientes.

**Demo:** recorrido completo grabable para portafolio y revisión del backlog de defectos.  
**Riesgo a vigilar:** comprometer calidad y seguridad por dedicar tiempo a elementos visuales.  
**Entregables:** MVP demostrable, documentación final y lista priorizada de mejoras posteriores.

---

## 6. Backlog transversal y riesgos

Estas actividades no constituyen sprints nuevos: se ejecutan cuando son necesarias.

| Tema | Práctica mínima | Primer sprint aplicable |
|---|---|---|
| Pruebas de arquitectura | `ApplicationModules.verify()` o equivalente | 0 y continuo |
| Aislamiento multiempresa | Intentos de acceso entre organizaciones | 1 y continuo |
| RLS | Política por tabla empresarial y prueba con rol de aplicación sin `BYPASSRLS` | 1 y continuo |
| Auditoría (VD-029) | Registrar acciones relevantes sin datos sensibles | Pendiente de planificar (P-16) |
| Permisos por recurso | Probar propiedad de tickets, notas y adjuntos | 2 y continuo |
| Seguridad documental | Filtro por organización y visibilidad antes de RAG | 3–4 |
| Idempotencia | Evitar duplicar recepciones y notificaciones | 5 |
| Costes de IA | Límite de uso y observabilidad mínima | 4 |
| Gestión de secretos | `.env.example`, variables, nunca claves reales | 0 y continuo |
| ADRs | Registrar elecciones nuevas antes de depender de ellas | Continuo |
| Nombre comercial | No asumir registro de VernuDesk; marca provisional | Continuo |

### Dependencias externas que **no están decididas**

- Servicio de LLM y embeddings.
- Proveedor de correo y estructura de bandejas.
- Almacenamiento de PDFs/adjuntos.
- Hosting y dominio de demo.
- Mecanismo final de autenticación web (sesión recomendada, pendiente de ratificación).
- Alcance MVP del diseño de datos v1.0, esquema RBAC, matriz de permisos y generación de UUID v7 (P-11 a P-15 en [`VERNUDESK_DECISIONES_TECNICAS.md`](./VERNUDESK_DECISIONES_TECNICAS.md#9-decisiones-abiertas-no-inventar-respuestas)).

El agente debe **proponer alternativas mínimas y documentar la elección** en el sprint que la necesita, en vez de escogerlas silenciosamente como si fueran requisitos acordados.

## 7. Ritual ligero de sprint

**Inicio:** revisar sprint anterior, seleccionar solo historias alcanzables, revisar dependencias y acordar una demo observable.  
**Durante:** trabajar en ramas/PR pequeños; actualizar checkboxes; ejecutar pruebas y documentar decisiones de arquitectura.  
**Cierre:** demostrar funcionalidad, anotar tests ejecutados, defectos, deuda técnica y qué se traslada.

Plantilla de cierre (copiar por sprint):

```markdown
## Cierre del Sprint N — AAAA-MM-DD
- Objetivo logrado: Sí / Parcial / No
- Historias terminadas: ...
- Demo / enlace / evidencia: ...
- Pruebas ejecutadas (comando y resultado): ...
- ADR creados o modificados: ...
- Defectos y riesgos abiertos: ...
- Trabajo que pasa al siguiente sprint: ...
```

## 8. Definición de MVP completo (condiciones de salida)

Marcar el MVP como completo **solo cuando todo lo siguiente se demuestre**, aunque implique extender sprints:

- [ ] Dos organizaciones tienen datos aislados en la misma aplicación.
- [ ] Una identidad global tiene roles diferentes por organización sin fuga de permisos.
- [ ] Clientes acceden por invitación y solo ven sus tickets.
- [ ] Agente puede asignar, comentar y resolver un ticket; adjuntos y notas internas respetan permisos.
- [ ] El correo entrante crea tickets sin duplicar y el sistema envía notificaciones.
- [ ] Los artículos/PDF están controlados por organización y nivel de visibilidad.
- [ ] El RAG responde a cliente y agente con fuentes y sin recuperar documentos no autorizados.
- [ ] El dashboard muestra métricas básicas acotadas a la empresa.
- [ ] Se documentan y ejecutan tests de seguridad multiempresa e integración.
- [ ] Existe una demo reproducible y documentación suficiente para alguien ajeno al proyecto.

## 9. Instrucciones para el agente de IA desarrollador

1. Leer este archivo junto con `docs/VERNUDESK_CONTEXT.md` y `docs/VERNUDESK_DECISIONES_TECNICAS.md` (rutas desde la raíz) **antes de producir código**.
2. Antes de ejecutar cada sprint, revisar el repositorio para separar **implementado**, **parcial** y **pendiente**; **nunca afirmar que una tarea está completa solo porque aparece marcada aquí**.
3. Construir **una aplicación Spring Boot, no microservicios**. Respetar módulos y APIs públicas; no acceder a `internal` de otro módulo.
4. Mantener **Angular + TypeScript** como frontend confirmado y PostgreSQL + pgvector como base; no sustituir tecnologías ni añadir plataformas sin decisión explícita y ADR.
5. Priorizar aislamiento multiempresa, autorización backend y datos de prueba ficticios. Tratar correo, adjuntos y PDF como entradas no confiables.
6. No saltar al siguiente sprint con criterios P0 sin cumplir; cuando exista bloqueo real, documentarlo y proponer la mínima alternativa.
7. Antes de cada cambio, explicar qué historia resuelve, qué módulos toca y cómo se comprobará.
8. No añadir funcionalidades fuera del MVP para “mejorar” el sistema; proponerlas al backlog posterior si tienen valor.
9. Mantener el nombre VernuDesk como provisional; evitar dependencias de branding difícil de modificar.
10. Finalizar cada sprint con el cierre documentado usando la plantilla de la sección 7.

---

**Siguiente paso recomendado:** Sprint 4 cerrado el 2026-12-23 ([`SPRINT_4_CIERRE.md`](./SPRINT_4_CIERRE.md)). Sprint 5 en curso: antes del correo, mejoras del asistente pedidas por el responsable (`VD-S5-09` a `VD-S5-12` hechas; la conversación sigue [ADR-0014](./adr/0014-conversacion-del-asistente.md)). Después, `VD-S5-01`: proponer el ADR del proveedor de correo (P-3) con opciones gratuitas o muy baratas.
