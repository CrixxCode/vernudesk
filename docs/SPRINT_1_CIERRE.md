# VernuDesk — Cierre del Sprint 1

> **Sprint:** 1 — Identidad global, organizaciones y autorización
> **Estado:** COMPLETADO (2026-12-18) — las diez historias completadas y los ocho criterios de aceptación con evidencia
> **Ubicación:** `docs/SPRINT_1_CIERRE.md` (antes `CURRENT_SPRINT.md`); el sprint operativo continúa en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md)
> **Última actualización:** 2026-12-18
> **Sprint anterior:** [Cierre del Sprint 0](SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](VERNUDESK_SPRINTS.md#sprint-1--identidad-global-organizaciones-y-autorización) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** una cuenta opera en dos organizaciones con roles distintos sin acceso cruzado, con aislamiento reforzado por RLS en PostgreSQL.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales). No marcar `Completado` si faltan criterios P0.

## 1. Alcance y decisiones vigentes

- Una identidad global puede pertenecer a varias organizaciones; cada membresía tiene rol y estado propios (VD-010).
- Roles organizacionales predefinidos: `OWNER`, `ADMIN`, `AGENT` y `CUSTOMER`; un solo propietario activo por organización (VD-021). Los clientes se incorporan mediante invitación (VD-011).
- RBAC con catálogo de roles y permisos por ámbito `PLATFORM`/`ORGANIZATION` (VD-022); roles de plataforma independientes, sin acceso automático a datos privados (VD-023).
- PostgreSQL compartido con esquemas por dominio, RLS en tablas empresariales y UUID v7 (VD-025 a VD-027). Referencia de modelo: [docs/database/](database/README.md) (VD-030); solo se crean las tablas de este sprint.
- La autorización se verifica en Spring Boot por identidad, organización, membresía activa, permiso y recurso; RLS es defensa en profundidad, no sustituto.
- Autenticación web: sesión de servidor con cookie y CSRF (VD-033, [ADR-0005](adr/0005-autenticacion-web-con-sesion-y-csrf.md)); persistencia con Spring Data JPA (VD-032).
- Application Shell aprobado (VD-031): alternativa D, sidebar colapsable, experiencia por rol y panel IA bajo demanda. La alternativa D es la dirección «Canvas» con el logotipo arriba, el selector de organización abajo, colapsado a iconos y tablas de «Console» ([`docs/design/shell/direction-approved.md`](design/shell/direction-approved.md)).

**Fuera de este sprint salvo confirmación (P-11):** equipos, clientes y empresas externas, transferencia de propiedad, feature flags, perfiles extendidos, sesiones/dispositivos persistentes y módulo `audit` (P-16).

## 2. Backlog del Sprint 1

El número de cada historia es su orden de ejecución recomendado. Las historias se renumeraron el 2026-12-09; la equivalencia con los números antiguos (usados en commits anteriores) está en [docs/VERNUDESK_SPRINTS.md](VERNUDESK_SPRINTS.md#sprint-1--identidad-global-organizaciones-y-autorización).

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S1-01` | P0 | BD, INFRA, BE | Fundación de BD: esquemas, rol de migraciones y rol de aplicación sin `SUPERUSER`/`BYPASSRLS`, contexto de tenant por transacción, UUID v7 y prueba de RLS entre dos organizaciones | Sprint 0; P-15 | **Completado** (2026-12-09; ADR-0003) |
| `VD-S1-02` | P0 | BD, BE | `User`, `Organization`, `OrganizationMembership` y `OrganizationInvitation` con migración y restricciones; roles `OWNER/ADMIN/AGENT/CUSTOMER`; propietario único | VD-S1-01 ✔ | **Completado** (2026-12-09; ADR-0004, entidades JPA) |
| `VD-S1-03` | P0 | BD, BE, DOC | Catálogo RBAC por ámbito, seeds de roles predefinidos y roles de plataforma | VD-S1-02 ✔; P-12 ✔, P-13 ✔ | **Completado** (2026-12-09; VD-036, ADR-0006, `V5`) |
| `VD-S1-04` | P0 | BE | Alta privada de organizaciones por el operador e invitación del primer propietario o administrador | VD-S1-02 ✔, VD-S1-03 ✔; P-5 | **Completado** (2026-12-18; VD-038, ADR-0008; API interna del operador) |
| `VD-S1-05` | P0 | BE, DOC | Autenticación, cierre de sesión y ADR de estrategia web | VD-S1-02 ✔; P-1 ✔ | **Completado** (2026-12-09; VD-033, ADR-0005) |
| `VD-S1-06` | P0 | BE | Consulta de organizaciones y rol de la cuenta autenticada | VD-S1-05 ✔ | **Completado** (2026-12-09; `GET /api/organizations`) |
| `VD-S1-07` | P0 | BE, BD | Validación de membresía activa y permiso en cada operación empresarial; fijar contexto RLS | VD-S1-01 ✔, VD-S1-03 ✔, VD-S1-05 ✔ | **Completado** (2026-12-16; `OrganizationAccess`) |
| `VD-S1-08` | P0 | BE | Invitaciones de un solo uso con expiración | VD-S1-02 ✔, VD-S1-07 ✔ | **Completado** (2026-12-16; VD-037, ADR-0007) |
| `VD-S1-09` | P1 | FE | UI Angular mínima de login, organización e invitación | VD-S1-05 ✔, VD-S1-06 ✔, VD-S1-08 ✔ | **Completado** (commits `a43f483`, `33961bb` y `13ada62`; aprobada por el responsable el 2026-12-18) |
| `VD-S1-10` | P1 | FE, DOC | Application Shell mínimo (VD-031), sin funcionalidad IA | VD-S1-06 ✔; P-17 ✔ | **Completado** (commits `13ada62` y `356fdf4`; aprobada por el responsable el 2026-12-18) |

## 3. Actividades por área

### Base de datos

- ✔ `V2__database_foundation.sql` (VD-S1-01): esquemas `identity` y `organizations`, permisos por defecto del rol de aplicación, `public.uuid_generate_v7()` y `public.current_organization_id()`.
- ✔ `V3__identity_and_organizations.sql` (VD-S1-02): `identity.users`, `organizations.organizations`, `organization_memberships` e `organization_invitations` con restricciones, propietario único, RLS y contexto de usuario de solo lectura ([ADR-0004](adr/0004-modelo-de-identidad-y-organizaciones.md)).
- ✔ `V4__password_credentials.sql` (VD-S1-05): `identity.user_password_credentials`, solo hashes con prefijo de `DelegatingPasswordEncoder`.
- ✔ `V5__rbac_catalog.sql` (VD-S1-03, VD-036): `roles`, `permissions`, `role_permissions` y `platform_user_roles` en `organizations`; ámbito garantizado por claves foráneas compuestas; *seeds* de la matriz v1; catálogo de solo lectura para el rol de aplicación; membresías e invitaciones con clave foránea al rol en lugar del `CHECK`.
- Migraciones siguientes desde `V6__…`; **no** usar `V001__…` (Flyway lo trataría como la versión de `V1__bootstrap.sql`).
- `UNIQUE (organization_id, id)` en entidades de organización; membresía única `(organization_id, user_id)`; correo global normalizado y único; `token_hash` de invitación único y como máximo una invitación pendiente por correo y organización.
- Políticas RLS (`ENABLE` + `FORCE`) en tablas con `organization_id`; pruebas con el rol de aplicación.
- Pruebas de migración desde BD vacía con Testcontainers.

### Backend

- Entidades y repositorios dentro de `identity/internal` y `organizations/internal`; contratos públicos mínimos en el paquete raíz.
- ✔ Spring Data JPA (VD-032; Hibernate 7.4 solo valida el esquema), Spring Security 7.2 y Bean Validation incorporados.
- ✔ Autenticación (VD-S1-05): `identity.internal.SecurityConfiguration` y `AuthenticationController` (`/api/auth/csrf`, `/login`, `/me`, `/logout`); denegación por defecto.
- ✔ Contexto de organización por transacción: `organizations.internal.OrganizationDatabaseContext` (VD-S1-01).
- ✔ Autorización por organización (VD-S1-07): contrato público `organizations.OrganizationAccess.require(organizationId, OrganizationPermission)` (una consulta: membresía `ACTIVE`, organización `ACTIVE` y permiso del rol; `404` si no es miembro activo, sin revelar si la organización existe; `403` sin el permiso; si autoriza, borra el contexto de usuario y fija el de la organización; exige transacción). Contrato `identity.AccountDirectory` para los nombres visibles. Endpoints `GET /api/organizations/{id}` (`organization:read`) y `GET /api/organizations/{id}/members` (`members:read`; sin correos). **Regla provisional:** la lista de miembros solo incluye membresías `ACTIVE` hasta que `members:manage` necesite las desactivadas.
- ✔ Organizaciones de la cuenta (VD-S1-06): contrato público `identity.CurrentAccount` (cuenta de la sesión), `organizations.internal.UserDatabaseContext` (fija `app.current_user_id` por transacción solo desde la sesión) y `GET /api/organizations`. **Regla provisional:** solo se listan membresías `ACTIVE` en organizaciones `ACTIVE`; las organizaciones `PENDING`, `SUSPENDED`, `ARCHIVED` y `PENDING_DELETION` quedan fuera hasta decidir sus reglas de acceso (VD-S1-04/VD-S1-07).
- ✔ Alta de organizaciones (VD-S1-04, VD-038, ADR-0008): `organizations.internal.PlatformAccess` (permiso de plataforma de la cuenta de la sesión), `PlatformOrganizations` y `PlatformOrganizationController`: `POST /api/platform/organizations` (`tenants:create`, organización `ACTIVE` sin miembros) y `POST /api/platform/organizations/{id}/first-admin-invitation` (`tenants:invite_first_admin`, `OWNER` o `ADMIN` mientras no haya ninguno activo; revoca las anteriores del operador). Segunda excepción al contexto RLS sin membresía. Sin pantalla ni listado de organizaciones.
- Mantener `ApplicationModules.verify()`; si se crea un módulo nuevo, actualizar `ApplicationModulesTests`.

### Frontend

- ✔ VD-S1-09 (commit `a43f483`; ajustes visuales en `13ada62`): login, selección de organización y aceptación de invitación, con el diseño de [`docs/design/login_mockup.png`](design/login_mockup.png) como guía para todas las pantallas (pantalla completa dividida: panel de marca y tarea; tema claro u oscuro según el sistema; una columna en móvil). Rutas `/login`, `/organizations`, `/o/:organizationId` (página provisional hasta el shell, VD-S1-10) e `/invitations/accept`. La sesión se recupera al arrancar (`/api/auth/csrf` y `/api/auth/me`) y vive solo en memoria; un `401` de la API con sesión abierta lleva al login con `returnUrl` (solo rutas internas). Fuente Geist mediante `@fontsource-variable/geist` (OFL). **Provisional:** textos de interfaz en inglés; «Forgot password?» solo muestra un aviso, porque no existe esa función (sin correo saliente hasta el Sprint 5); bordes de campo más claros que `--vd-border-control`, como en el mockup; tras crear la cuenta desde una invitación se inicia sesión automáticamente.
- ✔ VD-S1-10 (commit `13ada62`): Application Shell en `/o/:organizationId` con la alternativa D ([`direction-approved.md`](design/shell/direction-approved.md)): logotipo arriba, navegación por rol (Home para todos; Members con `members:read`; Invitations con `invitations:read`), cuenta con menú de tema y cierre de sesión, selector de organización abajo con el menú hacia arriba, colapsado a columna de iconos de 60 px (`[`), cajón en móvil y asistente como segundo lienzo bajo demanda (`J`, sin IA). Páginas Home, Members (tabla con la marca «You») e Invitations (invitar con el enlace mostrado una sola vez y botón de copiar, lista de pendientes y caducadas, revocación en dos pasos; las opciones siguen la matriz v1 y el servidor decide). La organización solo se abre si `GET /api/organizations/{id}` responde; con `404` vuelve al selector con un aviso. **Provisional:** tema y estado colapsado se guardan en `localStorage` (`vd-theme`, `vd-sidebar-collapsed`) como preferencias de visualización, nunca datos de sesión; las pantallas de acceso respetan también el tema elegido; textos en inglés.
- P-1 resuelto (ADR-0005): `HttpClient` con soporte XSRF (cookie `XSRF-TOKEN`, cabecera `X-XSRF-TOKEN`) y llamadas al mismo origen mediante el proxy de desarrollo; nada de tokens en `localStorage`. Los *guards* no sustituyen la autorización del backend.
- La página de aceptación lee `organization` y `token` del fragmento del enlace (`INVITATIONS_ACCEPT_URL#organization=…&token=…`, VD-037) y usa `POST /api/invitations/preview` y `/accept`.

### Infraestructura

- ✔ Roles separados (VD-S1-01): `docker/postgres/initdb/10-create-roles.sh` crea `vernudesk_owner` y `vernudesk_app`; `.env.example` documenta `DB_ADMIN_*`, `DB_OWNER_*` y `DB_APP_*`. Los volúmenes locales anteriores deben recrearse (ver README).
- Documentar en `.env.example` solo variables nuevas no sensibles.

### Documentación

- ✔ [ADR-0005](adr/0005-autenticacion-web-con-sesion-y-csrf.md) — autenticación web con sesión, cookie y CSRF.
- ✔ [ADR-0003](adr/0003-roles-de-base-de-datos-y-rls.md) — roles de BD, contexto de organización y RLS.
- ✔ [ADR-0004](adr/0004-modelo-de-identidad-y-organizaciones.md) — modelo de identidad y organizaciones (aceptado).
- ✔ [ADR-0006](adr/0006-catalogo-rbac-y-matriz-de-permisos.md) — catálogo RBAC y matriz de permisos v1 (VD-036).
- ✔ [ADR-0007](adr/0007-aceptacion-de-invitaciones-y-contexto-rls.md) — aceptación de invitaciones y contexto RLS sin membresía (VD-037).
- ✔ [ADR-0008](adr/0008-alta-de-organizaciones-por-el-operador.md) — alta de organizaciones por el operador de plataforma (VD-038).
- ✔ Descripción de la alternativa D (P-17): [`docs/design/shell/direction-approved.md`](design/shell/direction-approved.md).
- Actualizar README y [docs/ARRANQUE_LOCAL.md](ARRANQUE_LOCAL.md) si cambian variables o pasos de arranque.

## 4. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-15 — mecanismo UUID v7 | VD-S1-02 | Resuelto provisionalmente con `public.uuid_generate_v7()` (ADR-0003) |
| Aprobación de ADR-0004 y uso de Spring Data JPA | Cierre de VD-S1-02 | Resuelto el 2026-12-09 (ADR-0004 aceptado; VD-032) |
| P-12 — nombre/ubicación del esquema RBAC | VD-S1-03 | Resuelto el 2026-12-09 (VD-036: esquema `organizations`) |
| P-13 — matriz de permisos | VD-S1-03, VD-S1-07 | Resuelto el 2026-12-09 (VD-036: matriz v1, ADR-0006) |
| P-1 — estrategia de autenticación web | VD-S1-05 y siguientes | Resuelto el 2026-12-09 (VD-033, ADR-0005) |
| P-5 — mecanismo de alta de organizaciones | VD-S1-04 | Resuelto el 2026-12-18 (VD-038: API interna del operador, ADR-0008) |
| P-17 — descripción de la alternativa D | VD-S1-10 | Resuelto el 2026-12-18: dirección «Canvas» con el selector de organización abajo y el logotipo arriba |
| P-11 — alcance MVP del diseño de datos v1.0 | Alcance del sprint | No bloquea VD-S1-01 ni VD-S1-02 |

**Sin bloqueos:** todas las historias del sprint están completadas; falta registrar el cierre.

## 5. Criterios de aceptación del sprint

- [x] La misma cuenta es `AGENT` en Organización A y `CUSTOMER` en Organización B. *(Esquema, VD-S1-06, VD-S1-07 y por invitaciones en VD-S1-08: `sameAccountBecomesAgentInOneOrganizationAndCustomerInAnother`.)*
- [x] No accede a una organización a la que no pertenece. *(VD-S1-07: `404` sin revelar si existe.)*
- [x] La invitación válida crea membresía y la usada o expirada se rechaza. *(VD-S1-08: `InvitationIntegrationTests`.)*
- [x] Desactivar una membresía retira acceso sin borrar la cuenta global. *(VD-S1-02 y VD-S1-07: `disablingTheMembershipRemovesAccessButKeepsTheAccount`.)*
- [x] Una organización no puede tener dos propietarios activos. *(VD-S1-02: índice único parcial; las invitaciones nunca conceden `OWNER`.)*
- [x] Con el rol de aplicación, RLS impide acceder a filas de otra organización y no devuelve filas sin contexto. *(VD-S1-01 y VD-S1-02.)*
- [x] Un rol de plataforma no concede acceso a datos privados de las organizaciones. *(VD-S1-03 y VD-S1-07: operador `404`; como `CUSTOMER`, `403`.)*
- [x] Si se eligen cookies de sesión, la protección CSRF queda probada. *(VD-S1-05; también en la aceptación de invitaciones.)*

## 6. Definition of Done

- [x] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo. *(Backend: 126 pruebas; frontend: 105 pruebas en 15 archivos; evidencias por historia en esta página.)*
- [x] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos). *(Backend con pruebas de integración contra PostgreSQL real; frontend con pruebas unitarias en Vitest.)*
- [x] Migraciones Flyway versionadas, probadas desde BD vacía; RLS probado con el rol de aplicación. *(`V1`–`V5`, `PostgreSqlIntegrationTests`, `OrganizationDatabaseContextIntegrationTests`.)*
- [x] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [x] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real. *(VD-S1-09: 47 pruebas; VD-S1-10, mejoras visuales y auditoría: 105 pruebas en 15 archivos.)*
- [x] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio. *(OpenAPI con springdoc; ADR-0003 a ADR-0008; la contraseña de demostración es pública y solo local, documentada así.)*

## 7. Registro y bloqueos

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-01 | Sprint 0 cerrado con clon limpio; historial y pruebas en [SPRINT_0_CIERRE.md](SPRINT_0_CIERRE.md) | Backend JDK 24 y 21, PostgreSQL/Flyway, salud, Angular `npm ci`, build y tests: PASÓ | VD-S1-02 |
| 2026-12-01 | Documentada la puesta en marcha local en [ARRANQUE_LOCAL.md](ARRANQUE_LOCAL.md) | Revisión de comandos y configuración; servidores no reiniciados en esta tarea | VD-S1-02 |
| 2026-12-01 | Actualizadas en [BRAND_GUIDELINES.md](BRAND_GUIDELINES.md) las referencias de marca a `frontend/public/brand/` y `/brand/` | Búsqueda sin rutas antiguas; build Angular y copia de `brand/favicon.svg`: PASÓ | VD-S1-02 |
| 2026-12-09 | Documentación central actualizada con las decisiones VD-021 a VD-031 y el diseño de datos v1.0; Sprint 1 replanificado (VD-S1-01, VD-S1-03, VD-S1-10) | Solo documentación; sin cambios de código. Pruebas: NO EJECUTADO (no aplica) | VD-S1-01 |
| 2026-12-09 | **VD-S1-01 completada** (antes VD-S1-08). Roles `vernudesk_owner`/`vernudesk_app` (script `docker/postgres/initdb/10-create-roles.sh`, Compose y `.env.example`); Flyway como dueño y backend como rol de aplicación; `V2__database_foundation.sql`; `OrganizationDatabaseContext`; `TestDatabase` para pruebas con los mismos roles; smoke tests pasan a usar PostgreSQL y se elimina el perfil `test`; ADR-0003 | Ver tabla de evidencias | VD-S1-02 |
| 2026-12-09 | **VD-S1-02 en validación.** `V3__identity_and_organizations.sql`: usuarios globales (correo normalizado único), organizaciones (slug único), membresías (rol con `CHECK` provisional, membresía única, un solo `OWNER` activo) e invitaciones (`token_hash` único, una pendiente por correo y organización, invitador de la misma organización); RLS `FORCE` en las tablas de `organizations` y contexto de usuario de solo lectura (`public.current_user_id()`); ADR-0004 propuesto con las desviaciones respecto a `docs/database/` | Ver evidencias de VD-S1-02 | Aprobar ADR-0004 y decidir JPA; resolver P-1 o P-12/P-13 |
| 2026-12-09 | Decisiones del responsable: ADR-0004 aceptado, Spring Data JPA (VD-032) y sesión con cookie y CSRF (VD-033, resuelve P-1). **VD-S1-02 completada**: entidades y repositorios JPA de `identity` y `organizations` (UUID v7 con `@UuidGenerator`), Hibernate en modo `validate` | Ver evidencias de VD-S1-02 | VD-S1-05 |
| 2026-12-09 | **VD-S1-05 completada**: `V4__password_credentials.sql`, Spring Security con sesión de servidor, cookie `HttpOnly`/`SameSite=Lax`/`Secure`, CSRF con `XSRF-TOKEN`, endpoints `/api/auth/csrf`, `/login`, `/me`, `/logout`, denegación por defecto y respuestas *problem details*; ADR-0005 | Ver evidencias de VD-S1-05 | VD-S1-06 |
| 2026-12-09 | Incidencia: una herramienta externa de modernización creó la rama `modernize/java-20261209212411`, guardó el trabajo sin commit en un *stash* y subió el proyecto a Java 25 (commit `cfb4903`). Por decisión del responsable, el trabajo se restauró en `main` sobre Java 21; la subida a Java 25 se hará aparte, con su propia decisión, tras instalar el JDK 25. La rama se conserva sin fusionar para revisarla | Pruebas repetidas tras restaurar: PASÓ (JDK 24 y 21) | Decidir Java 25 (VD-034) |
| 2026-12-09 | **Subida a Java 25 LTS** (VD-034, aprobada por el responsable): JDK Temurin 25.0.5.1 instalado; `java.version` 25 en `backend/pom.xml`; README, arranque local, `AGENTS.md`, contexto, sprints y nota en ADR-0002 actualizados. La rama `modernize/java-20261209212411` de la herramienta externa no se usó | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test`: PASÓ, 56 pruebas, 0 fallos, Java 25.0.5.1; bytecode de clase 69 (Java 25) | VD-S1-06 |
| 2026-12-09 | **Documentación de la API** (VD-035, solicitada por el responsable): springdoc-openapi 3.2.1 con Swagger UI, solo con el perfil `local`; rutas públicas únicamente si está activada; CSRF reenviado por Swagger UI; endpoints de autenticación anotados y cierre de sesión documentado; README, arranque local y `AGENTS.md` actualizados. Trabajo de apoyo, fuera del backlog | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test`: PASÓ, 63 pruebas (7 nuevas), 0 fallos. Swagger UI en un arranque local real: NO EJECUTADO | VD-S1-06 |
| 2026-12-09 | **Datos de demostración locales** (solicitados por el responsable): `docker/postgres/dev-seed/demo-data.sql` crea la cuenta `admin@demo.vernudesk.test` y la organización `demo` con membresía `ADMIN`; idempotente, en una transacción y respetando RLS; documentado en arranque local. No es una migración ni resuelve P-5. Trabajo de apoyo, fuera del backlog | `DemoSeedIntegrationTests` (2): PASÓ. Comando documentado en un proyecto Compose aislado (V1–V4 aplicadas con `psql`, script ejecutado dos veces, comprobación con el rol de aplicación): PASÓ; entorno eliminado. Volumen local del responsable: NO EJECUTADO (no se tocó) | VD-S1-06 |
| 2026-12-09 | Entorno local del responsable actualizado (con su aprobación): `.env` completado con las variables de roles de VD-S1-01 y volumen `vernudesk_database_data` recreado (`docker compose down -v`; solo contenía el historial de `V1`) | Script de roles ejecutado al iniciar el volumen; backend `local` con JDK 25: salud `UP`, Flyway V1–V4 aplicadas; datos de demostración cargados; login, `/me`, logout (`204`) y `/me` tras logout (`401`) con la cuenta de demostración; Swagger UI `200` y `/v3/api-docs` con los cuatro endpoints: PASÓ | VD-S1-06 |
| 2026-12-09 | **VD-S1-06 completada**: `identity.CurrentAccount` (contrato público) y su implementación sobre el contexto de seguridad; `UserDatabaseContext`; servicio `AccountOrganizations` y `GET /api/organizations` (`id`, `slug`, `name`, `role`; ordenado por nombre), documentado en Swagger; regla provisional de organizaciones `ACTIVE`. Pruebas: pool Hikari limitado en `TestDatabase` (un contexto por clase agotaba las 100 conexiones del contenedor) | Ver evidencias de VD-S1-06 | P-12/P-13 (responsable) |
| 2026-12-09 | **Propuesta** de catálogo RBAC y matriz de permisos v1 ([ADR-0006](adr/0006-catalogo-rbac-y-matriz-de-permisos.md), estado Propuesto): tablas en el esquema `organizations`, ámbito garantizado por claves foráneas compuestas, rol como código con FK, 21 permisos de organización y 3 de plataforma (`PLATFORM_OPERATOR`), reglas de dominio y evaluación para VD-S1-07; siete preguntas abiertas. Solo diseño | Sin código ni migraciones. Pruebas: NO EJECUTADO (no aplica) | Respuesta del responsable a ADR-0006 |
| 2026-12-09 | Decisión del responsable: acepta las siete recomendaciones de ADR-0006 (VD-036; resuelve P-12 y P-13). **VD-S1-03 completada**: `V5__rbac_catalog.sql`, constantes `OrganizationPermission` y `PlatformPermission`, `RbacCatalogIntegrationTests`; pruebas existentes ajustadas al nuevo nombre de las restricciones de rol y a la excepción de RLS del catálogo global | Ver evidencias de VD-S1-03 | VD-S1-07 |
| 2026-12-09 | Datos de demostración ampliados (solicitado por el responsable): una cuenta por rol (`OWNER`, `ADMIN`, `AGENT`, `CUSTOMER` en `demo` y `PLATFORM_OPERATOR` sin membresía), misma contraseña de demostración; ARRANQUE_LOCAL y README actualizados. Trabajo de apoyo | `mvnw -q clean test`: PASÓ, 80 pruebas (`DemoSeedIntegrationTests` 3). Entorno local: script cargado y las cinco cuentas inician sesión; `GET /api/organizations` devuelve su rol y vacío para el operador: PASÓ | VD-S1-07 |
| 2026-12-16 | Verificación del trabajo sin commit de VD-S1-03. **VD-S1-07 en curso** con las pruebas escritas antes del código: `OrganizationAccessIntegrationTests` (12) a nivel HTTP sobre `GET /api/organizations/{id}` (`organization:read`) y `/members` (`members:read`): rol propio por organización, miembros solo de la organización pedida, `404` para organización ajena, inexistente (mismo `detail`), membresía desactivada, organización no activa y operador de plataforma; `403` para cliente sin `members:read`, permisos no trasladados entre organizaciones y rol de plataforma sin efecto; `401` sin sesión | `mvnw -q clean test` (JDK 25): PASÓ, 80 pruebas. `-Dtest=OrganizationAccessIntegrationTests`: FALLÓ como se esperaba, 6 de 12 (endpoints sin implementar); las 6 de `404`/`401` pasan solo porque la ruta no existe y aún no prueban nada | Implementar `OrganizationAccess` y los dos endpoints |
| 2026-12-16 | Commit `33c1c07` de VD-S1-03. **VD-S1-07 completada**: `OrganizationAccess`, `OrganizationMember`, excepciones `404`/`403` como *problem details*, `DatabaseOrganizationAccess`, `AccountDirectory`, `OrganizationQueries` y `OrganizationController`; pruebas del contrato en `DatabaseOrganizationAccessIntegrationTests`. AGENTS.md, ADR-0006, plan de sprints y arranque local actualizados | Ver evidencias de VD-S1-07 | VD-S1-08 |
| 2026-12-16 | Commit `f163494` de VD-S1-07. Decisiones del responsable sobre invitaciones (VD-037, ADR-0007: enlace devuelto una vez, token como credencial al aceptar, cuentas nuevas con riesgo anotado, reactivación). **VD-S1-08 completada**: `identity.AccountRegistration` (alta con contraseña, política provisional 12 caracteres a 72 bytes), `EmailAddresses` pública, `AccountDirectory.findIdByEmail`; en `organizations`, `InvitationTokens`, `OrganizationInvitations` (emitir, listar, revocar), `InvitationAcceptance` (vista previa y aceptación) y sus controladores; rutas públicas `POST /api/invitations/preview` y `/accept` con CSRF; excepción RLS documentada en AGENTS.md. README, arranque local, ADR-0004 y plan de sprints actualizados; criterios del sprint marcados con su evidencia | Ver evidencias de VD-S1-08 | VD-S1-09 (tras recibir *skills* e imágenes) |
| 2026-12-16 | **VD-S1-09 implementada** (pendiente de commit) a partir de `docs/design/login_mockup.png` y las *skills* de diseño del responsable: `AuthService` (sesión en memoria, CSRF), *guards*, interceptor de sesión caducada, páginas de login, selección de organización, inicio provisional de organización y aceptación de invitación (registro, inicio de sesión, confirmación u otra cuenta); proxy `/api` de desarrollo; fuente Geist; 7 archivos de pruebas Vitest. Corregido durante la verificación: un segundo enlace abierto con la página ya cargada no se procesaba (solo cambiaba el fragmento) | Ver evidencias de VD-S1-09 | Descripción de la alternativa D (P-17) para VD-S1-10 |
| 2026-12-16 | Commit `a43f483` de VD-S1-09. A petición del responsable, el marco de acceso se rehízo a pantalla completa tomando `docs/design/login_mockup.png` como guía (no como plantilla exacta): panel de marca al 54 % con colinas y onda en capas y una ventana de producto apaisada e inclinada que escala con el panel; formulario centrado a la derecha con campos de 44 px, radio 10 px y enlace «Forgot password?» con aviso | `npm run build`: PASÓ (sin avisos de presupuesto); `npm test -- --watch=false`: PASÓ (48 pruebas); capturas en claro, oscuro, móvil, 1280×720, 1440×900 y 1920×1080 | Revisión del responsable y commit; después P-17 |
| 2026-12-18 | **Propuesta de diseño para VD-S1-10** (solicitada por el responsable; P-17): tres prototipos HTML clicables del shell con la *skill* huashu-design (proceso simplificado: sin los seis bocetos previos ni capturas de referencias) en [`docs/design/shell/`](design/shell/directions.md): 1 Console (sidebar oscuro, asistente como tercera columna), 2 Canvas (lienzo elevado, sidebar que se oculta y reaparece desde el borde, asistente como segundo lienzo) y 3 Rail (riel de organizaciones, sidebar de la organización activa con su rol, asistente flotante). Mismos datos de ejemplo y navegación por rol según la matriz v1. Solo diseño: sin cambios en Angular | Recorrido automático por CDP en las tres (colapsar, `J`, `Esc`, cambio a `CUSTOMER` y `OWNER`, navegación, tema, asistente): PASÓ, sin errores de consola; capturas 1440×900 y 390×844 en `docs/design/shell/screenshots/`. `design_lint.py`: NO EJECUTADO (falta Playwright para Python) | Elección de dirección del responsable |
| 2026-12-18 | **Diseño del shell aprobado (P-17 resuelto).** El responsable elige la dirección 2 «Canvas» e intercambia la posición del selector de organización y el logotipo. Aplicado en `dir-2-canvas.html`: logotipo arriba; selector abajo del todo, bajo la cuenta, con el menú hacia arriba. Corregido además un fallo del prototipo: en móvil el fondo oscurecido tapaba el cajón. Descripción en [`direction-approved.md`](design/shell/direction-approved.md); VD-031 (actualización, sin cambiar la decisión), P-17, AGENTS.md, contexto y plan de sprints actualizados | Recorrido automático por CDP de Canvas: PASÓ, sin errores de consola; capturas nuevas 1440×900 (menú de organizaciones abierto hacia arriba) y 390×844 (cajón) revisadas | Implementar VD-S1-10 en Angular |
| 2026-12-18 | Ajustes del responsable al diseño aprobado: el sidebar colapsado deja una columna de iconos de 60 px con descripciones emergentes (antes desaparecía y reaparecía desde el borde; se retira ese gesto) y las tablas usan el formato de «Console» (caja con borde). Aplicado en `dir-2-canvas.html` y descrito en `direction-approved.md` | Recorrido automático por CDP de Canvas: PASÓ, sin errores de consola; capturas colapsado en claro y en oscuro con el menú de organizaciones, y en móvil, revisadas | Implementar VD-S1-10 en Angular |
| 2026-12-18 | El responsable confirma VD-S1-10 en el Sprint 1 con solo Home, Members e Invitations. **VD-S1-10 implementada** (pendiente de commit): `OrganizationShell` con `ActiveOrganization` para las páginas hijas, navegación por rol (`navigation.ts`, espejo de la matriz v1 solo para presentación), `ThemeService`, páginas Home, Members e Invitations, servicios `OrganizationsService.members` y `OrganizationInvitationsService`, estilos globales `styles/shell.css`; las pantallas de acceso siguen el tema elegido. Corregido durante la verificación: la miga de pan decía «Home» al abrir por dirección una sección que el rol no tiene, la tecla `J` se veía en móvil y la sombra del enlace «Skip to content» oculto asomaba en la esquina | Ver evidencias de VD-S1-10 | Revisión del responsable y commit de VD-S1-10 |
| 2026-12-18 | Mejora visual de Home, Members e Invitations a petición del responsable, con la *skill* ui-ux-pro-max (su sistema de diseño genérico proponía otra paleta y otra fuente; no se aplicó porque rigen la marca y la alternativa D; sí sus reglas de UX). Home: saludo según la hora, tarjetas con cifras (miembros, invitaciones pendientes) leídas de los mismos endpoints y lista «Coming next» por rol. Members: orden por rol, contador, etiquetas de rol con tinte y avatares con tono estable. Invitations: una sola acción principal, selector de rol con su descripción, enlace emitido como confirmación de éxito, caducidad relativa con fecha exacta al pasar el ratón, aviso de revocación y botón «Invite someone» en el estado vacío. Las tres: filas *skeleton* al cargar, `403` como aviso neutro con vuelta a Home (antes alerta roja) y «Try again» si no hay conexión; entrada escalonada que respeta `prefers-reduced-motion` | `npm run build`: PASÓ (sin avisos); `npm test -- --watch=false`: PASÓ (94 pruebas en 14 archivos); recorrido real por CDP en claro y oscuro, 1440×900 y 390×844, con las cuatro cuentas: PASÓ, sin errores de consola; invitaciones de prueba borradas | Revisión del responsable y commit de VD-S1-10 |
| 2026-12-18 | Mejora visual de las pantallas de acceso (VD-S1-09) a petición del responsable, con la misma *skill* y sin tocar el panel de marca del mockup. Login: texto de bienvenida, aviso de Bloq Mayús y nota sobre el acceso por invitación. Selector: iniciales y etiqueta de rol como en el shell, aviso informativo en azul (antes rojo), filas *skeleton* y pasos para quien no tiene organizaciones; barra de cuenta con avatar, nombre y correo. Invitación: tarjeta con rol y correo (el correo ya no se parte a mitad de palabra), requisito de contraseña que se marca al cumplirse, avisos informativos en azul, icono y botón en el enlace inválido. Corregido un fallo previo: los iconos de `.vd-alert` se encogían con textos largos (el selector `> svg` no alcanzaba el `<svg>` dentro de `<vd-icon>`) | `npm run build`: PASÓ (sin avisos); `npm test -- --watch=false`: PASÓ (102 pruebas en 15 archivos); recorrido real por CDP de login, selector e invitación (registro, inicio de sesión, otra cuenta, enlace inválido) en claro y oscuro, 1440×900 y 390×844: PASÓ, sin errores de consola; invitaciones de prueba borradas | Revisión del responsable y commit de VD-S1-09 (ajustes) y VD-S1-10 |
| 2026-12-18 | Auditoría con la *skill* `web-design-guidelines` (reglas de Vercel) de todas las vistas actuales (login, selector, invitación, shell, Home, Members, Invitations) y corrección de los hallazgos: foco en el primer campo con error al enviar (login e invitación) y en el botón de confirmación al revocar (vuelve a Revoke al cancelar); mensajes de credenciales con siguiente paso; `name` en los campos; `translate="no"` en marca, nombres, organizaciones y correos; contadores sin `aria-label` en `span` (texto oculto en su lugar); caducidad del enlace emitido en tiempo relativo en vez de formato fijo; `theme-color` sincronizado con el tema; `select` con colores explícitos; `overscroll-behavior: contain` en menú lateral y asistente; `touch-action` y color de pulsación; `text-wrap` en títulos y párrafos. No aplicados, a propósito: Title Case (la marca usa mayúscula inicial de frase), comillas tipográficas en apóstrofos (la guía de marca usa rectos), placeholders con ejemplo (las etiquetas flotantes los ocultan), aviso de cambios sin guardar y estado del formulario en la URL (poco valor con un solo campo) | `npm run build`: PASÓ (sin avisos); `npm test -- --watch=false`: PASÓ (105 pruebas en 15 archivos); recorrido real por CDP del acceso (claro y oscuro, escritorio y móvil) y del shell con las cuatro cuentas: PASÓ, sin errores de consola; invitaciones de prueba borradas | Revisión del responsable y commit de VD-S1-09 (ajustes) y VD-S1-10 |
| 2026-12-18 | Commit `13ada62` de VD-S1-10 y de los ajustes de VD-S1-09, hecho en la rama `vd-s1-10-application-shell` e integrado en `main` por avance rápido a petición del responsable; subido a `origin/main` y rama local borrada | `npm run build` y `npm test -- --watch=false` (105 pruebas) PASÓ antes del commit; `git push origin main` correcto (`33961bb..13ada62`) | Revisión del responsable; después VD-S1-04 cuando se resuelva P-5 |
| 2026-12-18 | A petición del responsable, el contenido de todas las páginas del shell se centra en el lienzo (`.vd-page` con `margin-inline: auto`, máximo 1180 px) en vez de quedar anclado a la izquierda; Home pierde su límite de 760 px y sus tarjetas se reparten el ancho (`auto-fit`). Anotado en `direction-approved.md` | `npm run build`: PASÓ; `npm test -- --watch=false`: PASÓ (105 pruebas en 15 archivos); recorrido real por CDP del shell a 1440 y 1920 px con las cuatro cuentas: PASÓ, sin errores de consola; invitaciones de prueba borradas; commit y subida a `main` a petición del responsable | Revisión del responsable; después VD-S1-04 cuando se resuelva P-5 |
| 2026-12-18 | El responsable aprueba VD-S1-09 y VD-S1-10 (completadas) y elige la opción recomendada para P-5. **VD-S1-04 completada:** API interna del operador sin pantalla (VD-038, ADR-0008), con `PlatformAccess`, `PlatformOrganizations` y `PlatformOrganizationController`; segunda excepción al contexto RLS sin membresía, recogida en AGENTS.md. Documentación: decisiones, sprints, contexto y arranque local | `.\mvnw.cmd test`: PASÓ (126 pruebas, 9 nuevas en `PlatformOrganizationsIntegrationTests`); prueba real con `curl` y la cuenta de operador: PASÓ; organización de prueba borrada | Cierre documentado del Sprint 1 |
| 2026-12-18 | Commit `80cd5c5` de VD-S1-04 (hecho por el responsable). **Cierre del Sprint 1** aprobado por el responsable: Definition of Done repasada, criterios marcados en VERNUDESK_SPRINTS.md y este documento movido a `docs/SPRINT_1_CIERRE.md`. P-11 resuelto (VD-039) | Sin cambios de código desde la última batería: backend 126 pruebas y frontend 105 pruebas, PASÓ | Sprint 2: VD-S2-01 |

### Evidencias de VD-S1-01

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Pruebas backend JDK 24 | `cd backend && .\mvnw.cmd -q test` | PASÓ | 16 pruebas, 0 fallos: módulos 1, BD 6, arranque 2, RLS 7 |
| Pruebas backend JDK 21 | `docker run ... maven:3.9.12-eclipse-temurin-21 mvn -q test` (repositorio montado, `-w /workspace/backend`, `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal`) | PASÓ | Java 21.0.10; 16 pruebas, 0 fallos |
| Migraciones desde BD vacía | `PostgreSqlIntegrationTests.flywayAppliesMigrationsAsOwnerRole` | PASÓ | V1 y V2 aplicadas por `vernudesk_owner` |
| Rol de aplicación | `backendConnectsAsRoleWithoutSuperuserOrBypassRls`, `applicationRoleCannotCreateObjects` | PASÓ | Sin `SUPERUSER`/`BYPASSRLS`; `permission denied` en `identity`, `organizations` y `public` |
| UUID v7 | `generatesTimeOrderedUuidVersion7` | PASÓ | Versión 7, variante RFC, marca temporal actual, orden temporal |
| RLS y contexto | `OrganizationDatabaseContextIntegrationTests` (7 pruebas) | PASÓ | Aislamiento A/B, sin contexto 0 filas, `WITH CHECK` rechaza escritura ajena, UPDATE/DELETE ajenos afectan 0 filas, contexto no sobrevive a la transacción, exige transacción, `FORCE` aplica al dueño |
| Arranque local real | Proyecto Compose aislado `vernudesk-s108` (puerto 55433, `.env` temporal) + `spring-boot:run` perfil `local` en puerto 18080; consultas `psql` | PASÓ | Script de roles ejecutado; salud `UP` con `db: UP`; Flyway V1/V2 por `vernudesk_owner`; conexión del backend como `vernudesk_app`; esquemas del dueño. Entorno aislado eliminado después |
| Volumen local del responsable | — | NO EJECUTADO | No se modificó; requiere actualizar `.env` y `docker compose down -v` (ver README) |

### Evidencias de VD-S1-02

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Pruebas backend JDK 24 | `cd backend && .\mvnw.cmd -q test` | PASÓ | Al cerrar la historia, junto con VD-S1-05: 56 pruebas, 0 fallos (módulos 1, BD 8, arranque 2, autenticación 12, usuarios 5, contexto RLS 7, persistencia JPA 4, organizaciones 17) |
| Pruebas backend JDK 21 | `tar` de las fuentes a `maven:3.9.12-eclipse-temurin-21` + `mvn -q test` (el montaje directo del repositorio falló al leer archivos nuevos) | PASÓ | Java 21.0.10; 56 pruebas, 0 fallos |
| Entidades JPA frente al esquema | Arranque con `spring.jpa.hibernate.ddl-auto=validate` en todas las pruebas | PASÓ | Las 7 entidades coinciden con `V3`/`V4` |
| JPA bajo RLS | `OrganizationPersistenceIntegrationTests` (4) | PASÓ | UUID v7 asignado al persistir y contexto fijado antes del *flush*; los repositorios solo ven la organización enlazada; contexto de usuario con JPA; desactivar una membresía conserva la cuenta global |
| Migraciones desde BD vacía | `PostgreSqlIntegrationTests.flywayAppliesMigrationsAsOwnerRole` | PASÓ | V1, V2 y V3 aplicadas por `vernudesk_owner` |
| Propiedad, permisos y RLS | `sprintOneTablesBelongToOwnerAndCannotBeTruncatedByApplicationRole`, `everyOrganizationsTableEnforcesRowLevelSecurity` | PASÓ | Tablas del dueño, sin `TRUNCATE` para la aplicación, `ENABLE` + `FORCE` en todo `organizations` |
| Restricciones de usuarios | `UserSchemaIntegrationTests` (5) | PASÓ | UUID v7, correo único y normalizado, estado y nombre válidos |
| Membresías e invitaciones | `OrganizationSchemaIntegrationTests` (17) | PASÓ | Misma cuenta `AGENT` en A y `CUSTOMER` en B; un solo `OWNER` activo; slug, token e invitación pendiente únicos; FK compuesta del invitador; aislamiento A/B, sin contexto 0 filas, escrituras ajenas rechazadas; contexto de usuario solo lectura y limitado a lo propio |
| Arranque local real | — | NO EJECUTADO | Sin cambios de configuración; la migración se aplicará al arrancar con un volumen actualizado |

### Evidencias de VD-S1-05

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Inicio de sesión y sesión | `AuthenticationIntegrationTests` (12, MockMvc y HTTP real) | PASÓ | Sesión utilizable tras el login, correo normalizado, nuevo identificador de sesión |
| Respuesta única ante fallos | `rejectedSignInsAllLookTheSameAndCreateNoSession` | PASÓ | Contraseña incorrecta, correo desconocido, cuenta desactivada, sin contraseña y más de 72 bytes: mismo `401`, sin sesión |
| CSRF | `signInWithoutCsrfTokenIsForbidden`, `signOutWithoutCsrfTokenIsForbidden`, flujo HTTP real | PASÓ | `403` sin token; el token se rota tras el login y el anterior deja de valer (criterio del sprint sobre CSRF) |
| Cookies | `browserFlowUsesHttpOnlySessionCookieAndRotatesTheCsrfToken` | PASÓ | `JSESSIONID` con `HttpOnly`, `SameSite=Lax` y `Secure` |
| Cierre de sesión | `signOutInvalidatesTheSession` y flujo HTTP real | PASÓ | `204`; después, `401` |
| Denegación por defecto | `apiRequiresAuthenticationAndAnswersWithProblemDetails`, `pathsOutsideTheApiAreDeniedByDefault` | PASÓ | `401` *problem details* sin sesión; rutas fuera de `/api` rechazadas |
| Almacenamiento de contraseñas | `passwordsAreStoredAsDelegatingEncoderHashes` | PASÓ | Prefijo `{bcrypt}`; `CHECK` rechaza texto plano |
| Arranque local real | — | NO EJECUTADO | En ese momento no había forma de crear cuentas con contraseña; cubierto después con los datos de demostración y las invitaciones (VD-S1-08) |

### Evidencias de VD-S1-06

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test` | PASÓ | 74 pruebas, 0 fallos (9 nuevas) |
| Rol propio en cada organización | `sameAccountHasItsOwnRoleInEachOrganization` | PASÓ | Misma cuenta `AGENT` en A y `CUSTOMER` en B; la organización C de otra cuenta no aparece |
| Otra cuenta | `anotherAccountOnlySeesItsOwnOrganizations` | PASÓ | En una organización compartida cada cuenta ve solo su rol; la organización ajena no aparece |
| Membresía desactivada y organizaciones no activas | `disabledMembershipsAndInactiveOrganizationsAreNotListed` | PASÓ | Fuera: membresía `DISABLED` y organizaciones `PENDING`, `SUSPENDED`, `ARCHIVED`, `PENDING_DELETION` |
| Identificadores del cliente | `identifiersSentByTheClientAreIgnored` | PASÓ | `userId`/`organizationId` en la petición no cambian el resultado |
| Sin sesión / sin membresías | `requiresAnAuthenticatedSession`, `accountWithoutMembershipsGetsAnEmptyList` | PASÓ | `401` *problem details*; `[]` |
| Contexto de usuario | `UserDatabaseContextIntegrationTests` (3) | PASÓ | Solo desde la cuenta autenticada; no se fija si es anónima; exige transacción; no sobrevive a la transacción |
| Módulos | `ApplicationModulesTests` | PASÓ | `organizations` usa solo la API pública de `identity` |
| Arranque local real | Backend `local` reiniciado; flujo HTTP con la cuenta de demostración | PASÓ | Sin sesión `401`; con sesión `[{"slug":"demo","name":"Demo Organization","role":"ADMIN",…}]`; presente en `/v3/api-docs` |

### Evidencias de VD-S1-03

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test` | PASÓ | 79 pruebas, 0 fallos (5 nuevas) |
| Matriz v1 sembrada | `seededRolesAndGrantsMatchMatrixV1`, `seededPermissionsMatchTheJavaConstants` | PASÓ | Roles y permisos por ámbito iguales a la matriz de ADR-0006 y a las constantes Java |
| Ámbitos separados | `scopesCannotBeMixed` | PASÓ | Permiso de plataforma a rol de organización, permiso de organización al operador y rol de organización como rol de plataforma: rechazados por clave foránea |
| Catálogo de solo lectura | `applicationRoleCanOnlyReadTheCatalog`, `platformOperatorCanBeAssignedByTheOwnerRole` | PASÓ | El rol de aplicación solo tiene `SELECT` y no puede asignarse `PLATFORM_OPERATOR`; el rol dueño sí |
| Roles de membresías e invitaciones | `OrganizationSchemaIntegrationTests` | PASÓ | Rol desconocido o de plataforma (`PLATFORM_OPERATOR`) rechazado por `fk_organization_*_role` |
| Migraciones desde BD vacía | `PostgreSqlIntegrationTests` | PASÓ | V1–V5 por el rol dueño; tablas nuevas del dueño, sin `TRUNCATE`; RLS en todas las tablas de `organizations` salvo el catálogo global |
| Arranque local real | Backend `local` reiniciado sobre el volumen existente | PASÓ | Flyway aplicó V5; recuentos OWNER 20, ADMIN 19, AGENT 14, CUSTOMER 8, PLATFORM_OPERATOR 3; `GET /api/organizations` con la cuenta de demostración y repetición del script de demostración sin errores |


### Evidencias de VD-S1-07

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test` | PASÓ | 97 pruebas, 0 fallos (17 nuevas) |
| Pruebas escritas antes del código | `-Dtest=OrganizationAccessIntegrationTests` antes de implementar | FALLÓ (esperado) | 6 de 12; las de `404`/`401` pasaban solo porque la ruta no existía |
| Rol propio y permisos no trasladados | `memberReadsItsOrganizationWithItsOwnRoleThere`, `permissionsAreNotCarriedAcrossOrganizations` | PASÓ | `AGENT` en A y `CUSTOMER` en B; `OWNER` en A con `403` en los miembros de B, donde es `CUSTOMER` |
| No miembro activo: `404` | `accountCannotReachAnOrganizationItDoesNotBelongTo`, `foreignAndNonexistentOrganizationsLookTheSame`, `disablingTheMembershipRemovesAccessButKeepsTheAccount`, `inactiveOrganizationsAreNotReachable`, `identifiersSentByTheClientAreIgnored` | PASÓ | Organización ajena e inexistente con el mismo *detail*; membresía desactivada sin borrar la cuenta (`/api/auth/me` 200); `PENDING`, `SUSPENDED`, `ARCHIVED`, `PENDING_DELETION` |
| Sin permiso: `403` | `customerCanReadTheOrganizationButNotItsMembers` | PASÓ | `CUSTOMER` sin `members:read` |
| Rol de plataforma | `platformOperatorHasNoAccessToOrganizationData`, `platformRoleAddsNothingToACustomerMembership` | PASÓ | Operador sin membresía: `404`; operador que además es `CUSTOMER`: `403` en los miembros |
| Miembros de la organización pedida | `membersListContainsOnlyTheRequestedOrganization` | PASÓ | No aparecen miembros de otra organización |
| Contrato y contexto RLS | `DatabaseOrganizationAccessIntegrationTests` (5) | PASÓ | Fija solo el contexto de la organización y borra el de usuario; no sobrevive a la transacción; si deniega, no fija nada; permisos exactos del `CUSTOMER`; exige transacción; rechaza peticiones anónimas |
| Módulos | `ApplicationModulesTests` | PASÓ | `organizations` usa solo `identity.CurrentAccount` y `identity.AccountDirectory` |
| Arranque local real | Compose + backend `local` en el puerto 18080 con las cuentas de demostración; servicios detenidos después | PASÓ | `OWNER`/`AGENT`: 200 en organización y miembros (4, sin correos); `CUSTOMER`: 200 y 403; operador: 404 y 404; id desconocido 404; sin sesión 401; id mal formado 400; endpoints presentes en `/v3/api-docs` |


### Evidencias de VD-S1-08

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `JAVA_HOME=<jdk-25> .\mvnw.cmd -q clean test` | PASÓ | 117 pruebas, 0 fallos (20 nuevas) |
| Token visible una vez | `adminInvitesACustomerAndSeesTheTokenOnlyOnce` | PASÓ | 43 caracteres; en la BD solo su SHA-256; el listado no lo incluye; correo normalizado |
| Permisos y reglas de rol | `onlyMembersWithInvitationsManageCanInvite`, `onlyTheOwnerInvitesAdministratorsAndNobodyInvitesOwners`, `anAdministratorCannotRevokeAnAdminInvitation` | PASÓ | `AGENT`/`CUSTOMER` `403`; no miembro `404`; `ADMIN` no invita ni revoca `ADMIN`; `OWNER` no invitable (`400`) |
| Duplicados y miembros | `aSecondPendingInvitationIsRejectedButAnExpiredOneIsReplaced`, `activeMembersCannotBeInvitedAgain`, `invalidRequestsAreRejected` | PASÓ | `409` con pendiente vigente; la caducada pasa a `EXPIRED` y se emite otra; miembro activo `409`; correo o rol inválidos `400` |
| Revocación | `revokedInvitationsCannotBeAccepted`, `invitationsOfAnotherOrganizationCannotBeRevoked` | PASÓ | `204`, después `404` al aceptar y `409` al revocar otra vez; sin revocación cruzada entre organizaciones |
| Cuenta nueva | `aNewPersonAcceptsWithANewAccountAndCanSignIn`, `aNewAccountNeedsANameAndAValidPassword` | PASÓ | Vista previa, aceptación, inicio de sesión y rol `CUSTOMER`; nombre o contraseña inválidos `400` sin crear cuenta ni consumir la invitación |
| Un solo uso, caducidad y token | `anInvitationCanBeUsedOnlyOnce`, `expiredInvitationsAreRejected`, `wrongTokensAndWrongOrganizationsLookTheSame`, `invitationsOfAnInactiveOrganizationCannotBeAccepted` | PASÓ | Segunda aceptación y caducada `404`; token u organización equivocados, inexistentes o mal formados: mismo `404`; organización suspendida `404` |
| Cuenta existente | `anExistingAccountMustSignInWithTheInvitedAddress`, `aSignedInAccountCannotAcceptAnInvitationForANewAddress` | PASÓ | Sin sesión `401`, otra cuenta `403`, la propia `200` sin cambiar la contraseña; con sesión no se crea otra cuenta (`403`) |
| Criterios del sprint | `sameAccountBecomesAgentInOneOrganizationAndCustomerInAnother`, `aDisabledMembershipIsReactivatedWithTheInvitedRole`, `acceptanceRequiresTheCsrfToken` | PASÓ | `AGENT` en A y `CUSTOMER` en B (sin `members:read` en B); reactivación de la misma fila; `403` sin CSRF |
| Módulos | `ApplicationModulesTests` | PASÓ | `organizations` usa solo la API pública de `identity` |
| Concurrencia | — | NO EJECUTADO | El bloqueo `FOR UPDATE` de la fila no tiene prueba concurrente específica |
| Arranque local real | Compose + backend `local` en el puerto 18080 con `admin@`/`agent@demo.vernudesk.test`; cuenta de prueba borrada y servicios detenidos después | PASÓ | `AGENT` invita `403`; `ADMIN` `201` con enlace `…/invitations/accept#organization=…&token=…`; listado sin token; vista previa y aceptación anónimas `200`; segunda aceptación `404`; la cuenta nueva inicia sesión y ve `demo` como `CUSTOMER`; cuatro rutas en `/v3/api-docs` |

### Evidencias de VD-S1-04

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Suite backend JDK 25 | `cd backend && .\mvnw.cmd test` | PASÓ | 126 pruebas, 0 fallos (9 nuevas); incluye `ApplicationModulesTests` |
| Alta sin membresía ni datos | `theOperatorCreatesAnActiveOrganizationWithoutBecomingAMember` | PASÓ | Organización `ACTIVE`, 0 membresías; el operador recibe `404` en la organización y en sus miembros |
| Permiso de plataforma | `onlyAccountsWithTheCreatePermissionCanCreate`, `membersCannotUseTheOperatorsInvitation` | PASÓ | `OWNER` de otra organización `403`; anónimo `401`; sin CSRF `403`; un miembro no usa el endpoint del operador |
| Validación | `invalidOrDuplicateSlugsAreRejected` | PASÓ | *Slug* repetido `409`; *slug* o nombre inválidos `400` |
| Primer responsable | `theFirstOwnerAcceptsAndThenTheOperatorCannotInviteAgain`, `theFirstInvitationCanGrantAdminButNoOtherRole`, `anOrganizationWithAnActiveAdministratorIsManagedByItsMembers` | PASÓ | Acepta por el flujo normal como `OWNER`; después `409`; `ADMIN` sí, `AGENT`/`CUSTOMER` `400` |
| Reemisión | `aNewFirstInvitationRevokesThePreviousOne` | PASÓ | El enlace anterior da `404` en la vista previa y al aceptar |
| Organización no válida | `theOperatorOnlyInvitesIntoActiveOrganizationsThatExist` | PASÓ | Suspendida o inexistente `404` |
| Arranque local real | Backend `local` reiniciado; `curl` con `operator@demo.vernudesk.test` | PASÓ | Login 200; alta 201 (`ACTIVE`); primera invitación 201 (`OWNER`, token de 43 caracteres); lectura de la organización por el operador 404. Organización de prueba borrada después como rol dueño |

### Evidencias de VD-S1-09

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Build | `npm run build` (en `frontend/`) | PASÓ | Sin avisos; paquete inicial 347 kB (90 kB transferidos) |
| Pruebas unitarias | `npm test -- --watch=false` | PASÓ | 47 pruebas en 7 archivos: `AuthService` (sin datos en `localStorage`/`sessionStorage`), `safeReturnUrl` (rechaza otros orígenes y `//`), `AfterSignIn`, `parseInvitationFragment`, política de contraseñas (72 bytes UTF-8), página de login (validación, `401`, sin conexión, `returnUrl`) y página de invitación (cuatro pasos, `404`, `400`, token fuera de la barra de direcciones, segundo enlace) |
| Mutación | Procesar solo el primer fragmento | PASÓ | La prueba del segundo enlace falla con el error original y pasa con la corrección |
| Recorrido real | Compose + backend `local` (8080) + `ng serve` con proxy; Chrome sin interfaz por CDP, 1440×900 y 390×844, claro y oscuro | PASÓ | Login erróneo y correcto; `AGENT` con una organización entra directamente en `/o/<demo>`; selector; cierre de sesión; enlace inválido; invitación a cuenta existente (paso de inicio de sesión); cuenta nueva: contraseña corta rechazada, alta, inicio de sesión y llegada a `/o/<demo>` como `CUSTOMER`; el fragmento desaparece de la URL |
| Limpieza | SQL como dueño con contexto de la organización demo | PASÓ | Borradas la cuenta `s109-new@local.invalid` y las dos invitaciones de la prueba; servicios y PostgreSQL detenidos |
| Auditoría de diseño | *skill* `web-design-guidelines` | PASÓ (2026-12-18) | Ejecutada después sobre todas las vistas y hallazgos corregidos (ver registro del 2026-12-18); los no aplicados están justificados allí |

### Evidencias de VD-S1-10

| Comprobación | Comando o procedimiento | Resultado | Observación |
|---|---|---|---|
| Build | `npm run build` (en `frontend/`) | PASÓ | Sin avisos de presupuesto; paquete inicial 425 kB (107 kB transferidos) |
| Pruebas unitarias | `npm test -- --watch=false` | PASÓ | 94 pruebas en 14 archivos tras la mejora visual (80 en la primera versión; 33 nuevas): navegación y capacidades por rol, `ThemeService`, shell (organización confirmada por el servidor, entradas por rol, `404` al selector con aviso, colapsar y recordar, `[`/`J`/`Esc`, selector de organización, tema, cierre de sesión, miga de pan), Members (marca «You», `403`, sin conexión) e Invitations (lista, vacío, `403`, roles ofrecidos por rol, validación, enlace mostrado una vez, copiar, `409` con el motivo del servidor, revocación con confirmación, sin revocar invitaciones `ADMIN` siendo `ADMIN`) |
| Recorrido real | Compose + backend `local` (8080) + `ng serve` con proxy; Chrome sin interfaz por CDP con las cuentas de demostración; 1440×900 y 390×844; tema del sistema claro y oscuro | PASÓ, sin errores de consola | `OWNER`: Home, Members, invitación a `CUSTOMER` con enlace y revocación; colapsado, tema oscuro, asistente y menú de organizaciones. `AGENT`: Home y Members. `CUSTOMER`: solo Home, y `/members` por dirección muestra el `403` del servidor. `ADMIN` en móvil: cajón y formulario. Organización ajena: vuelta al selector con aviso. Login con tema oscuro elegido y sistema claro |
| Limpieza | SQL como dueño con contexto de la organización demo | PASÓ | Borradas las dos invitaciones revocadas de `shell-check@example.test`; servicios y PostgreSQL detenidos |
| Auditoría de diseño | *skill* `web-design-guidelines` | PASÓ (2026-12-18) | Ejecutada sobre todas las vistas y hallazgos corregidos (ver registro del 2026-12-18) |

## 8. Cierre del Sprint 1 — 2026-12-18

- **Objetivo logrado:** Sí. Una cuenta opera en varias organizaciones con roles distintos, sin acceso cruzado, con RLS activo en PostgreSQL.
- **Historias terminadas:** las diez: VD-S1-01 a VD-S1-10.
- **Demo / evidencia:** iniciar sesión con las cuentas de demostración, elegir organización y ver el shell adaptado al rol; abrir una organización ajena devuelve al selector con un aviso (la API responde `404`); el operador de plataforma crea una organización y no puede leer sus datos. Recorridos reales por CDP y `curl` registrados en las evidencias de cada historia.
- **Pruebas ejecutadas:**
  - `cd backend && .\mvnw.cmd test`: PASÓ (126 pruebas, 0 fallos; incluye RLS con el rol de aplicación, Spring Modulith y la carga de datos de demostración).
  - `cd frontend && npm run build`: PASÓ (sin avisos); `npm test -- --watch=false`: PASÓ (105 pruebas en 15 archivos).
- **ADR creados:** [ADR-0003](adr/0003-roles-de-base-de-datos-y-rls.md) (roles de BD y RLS), [ADR-0004](adr/0004-modelo-de-identidad-y-organizaciones.md) (identidad y organizaciones), [ADR-0005](adr/0005-autenticacion-web-con-sesion-y-csrf.md) (sesión y CSRF), [ADR-0006](adr/0006-catalogo-rbac-y-matriz-de-permisos.md) (RBAC y matriz v1), [ADR-0007](adr/0007-aceptacion-de-invitaciones-y-contexto-rls.md) (aceptación de invitaciones) y [ADR-0008](adr/0008-alta-de-organizaciones-por-el-operador.md) (alta por el operador). Decisiones VD-032 a VD-039.
- **Defectos y riesgos abiertos:**
  - Nadie verifica que el invitado controle su correo y quien invita ve el token (VD-037), hasta tener correo saliente (P-3, Sprint 5).
  - Sin prueba concurrente específica del bloqueo `FOR UPDATE` al aceptar invitaciones.
  - Sin auditoría de acciones (VD-029; P-16 sin planificar).
  - Sin listado de organizaciones ni pantalla para el operador; una organización iniciada con un `ADMIN` no tiene `OWNER`.
  - Textos de la interfaz solo en inglés; tema y estado del menú en `localStorage` como preferencias (provisional).
- **Trabajo que pasa al siguiente sprint:** ninguna historia. Quedan como pendientes transversales P-16 (auditoría) y P-3 (correo).

## 9. Siguiente acción

Sprint 2 en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md), empezando por VD-S2-01.
