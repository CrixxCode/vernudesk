# VernuDesk — Sprint actual

> **Sprint:** 1 — Identidad global, organizaciones y autorización
> **Estado:** EN CURSO (VD-S1-01 completada)
> **Última actualización:** 2026-12-09
> **Sprint anterior:** [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-1--identidad-global-organizaciones-y-autorización) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** una cuenta opera en dos organizaciones con roles distintos sin acceso cruzado, con aislamiento reforzado por RLS en PostgreSQL.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales). No marcar `Completado` si faltan criterios P0.

## 1. Alcance y decisiones vigentes

- Una identidad global puede pertenecer a varias organizaciones; cada membresía tiene rol y estado propios (VD-010).
- Roles organizacionales predefinidos: `OWNER`, `ADMIN`, `AGENT` y `CUSTOMER`; un solo propietario activo por organización (VD-021). Los clientes se incorporan mediante invitación (VD-011).
- RBAC con catálogo de roles y permisos por ámbito `PLATFORM`/`ORGANIZATION` (VD-022); roles de plataforma independientes, sin acceso automático a datos privados (VD-023).
- PostgreSQL compartido con esquemas por dominio, RLS en tablas empresariales y UUID v7 (VD-025 a VD-027). Referencia de modelo: [docs/database/](docs/database/README.md) (VD-030); solo se crean las tablas de este sprint.
- La autorización se verifica en Spring Boot por identidad, organización, membresía activa, permiso y recurso; RLS es defensa en profundidad, no sustituto.
- La estrategia de autenticación web sigue **pendiente** para VD-S1-05 (P-1). Sesión con cookie y CSRF es una recomendación, no una decisión ratificada.
- Application Shell aprobado (VD-031): alternativa D, sidebar colapsable, experiencia por rol y panel IA bajo demanda.

**Fuera de este sprint salvo confirmación (P-11):** equipos, clientes y empresas externas, transferencia de propiedad, feature flags, perfiles extendidos, sesiones/dispositivos persistentes y módulo `audit` (P-16).

## 2. Backlog del Sprint 1

El número de cada historia es su orden de ejecución recomendado. Las historias se renumeraron el 2026-12-09; la equivalencia con los números antiguos (usados en commits anteriores) está en [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-1--identidad-global-organizaciones-y-autorización).

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S1-01` | P0 | BD, INFRA, BE | Fundación de BD: esquemas, rol de migraciones y rol de aplicación sin `SUPERUSER`/`BYPASSRLS`, contexto de tenant por transacción, UUID v7 y prueba de RLS entre dos organizaciones | Sprint 0; P-15 | **Completado** (2026-12-09; ADR-0003) |
| `VD-S1-02` | P0 | BD, BE | `User`, `Organization`, `OrganizationMembership` y `OrganizationInvitation` con migración y restricciones; roles `OWNER/ADMIN/AGENT/CUSTOMER`; propietario único | VD-S1-01 ✔ | Pendiente; desbloqueada |
| `VD-S1-03` | P0 | BD, BE, DOC | Catálogo RBAC por ámbito, seeds de roles predefinidos y roles de plataforma | VD-S1-02; P-12, P-13 | Pendiente; bloqueada por P-12/P-13 |
| `VD-S1-04` | P0 | BE | Alta privada de organizaciones por el operador e invitación del primer propietario o administrador | VD-S1-02, VD-S1-03; P-5 | Pendiente |
| `VD-S1-05` | P0 | BE, DOC | Autenticación, cierre de sesión y ADR de estrategia web | VD-S1-02; P-1 | Pendiente; bloqueada por P-1 |
| `VD-S1-06` | P0 | BE | Consulta de organizaciones y rol de la cuenta autenticada | VD-S1-05 | Pendiente |
| `VD-S1-07` | P0 | BE, BD | Validación de membresía activa y permiso en cada operación empresarial; fijar contexto RLS | VD-S1-01, VD-S1-03, VD-S1-05 | Pendiente |
| `VD-S1-08` | P0 | BE | Invitaciones de un solo uso con expiración | VD-S1-02, VD-S1-07 | Pendiente |
| `VD-S1-09` | P1 | FE | UI Angular mínima de login, organización e invitación | VD-S1-05, VD-S1-06, VD-S1-08 | Pendiente; esqueleto Angular creado |
| `VD-S1-10` | P1 | FE, DOC | Application Shell mínimo (VD-031), sin funcionalidad IA | VD-S1-06; P-17 | Pendiente; bloqueada por P-17; ubicación en este sprint por confirmar |

## 3. Actividades por área

### Base de datos

- ✔ `V2__database_foundation.sql` (VD-S1-01): esquemas `identity` y `organizations`, permisos por defecto del rol de aplicación, `public.uuid_generate_v7()` y `public.current_organization_id()`.
- Migraciones siguientes desde `V3__…`; **no** usar `V001__…` (Flyway lo trataría como la versión de `V1__bootstrap.sql`).
- Esquema RBAC cuando se resuelva P-12 (`authorization` es palabra reservada); concederle permisos al rol de aplicación como en `V2`.
- `UNIQUE (organization_id, id)` en entidades de organización; membresía única `(organization_id, user_id)`; correo global normalizado y único; `token_hash` de invitación único y como máximo una invitación pendiente por correo y organización.
- Políticas RLS (`ENABLE` + `FORCE`) en tablas con `organization_id`; pruebas con el rol de aplicación.
- Pruebas de migración desde BD vacía con Testcontainers.

### Backend

- Entidades y repositorios dentro de `identity/internal` y `organizations/internal`; contratos públicos mínimos en el paquete raíz.
- Incorporar las dependencias que las historias requieran (Spring Data JPA, Spring Security) verificando compatibilidad con Spring Boot 4.2.0; hoy el backend usa `spring-boot-starter-jdbc`.
- ✔ Contexto de organización por transacción: `organizations.internal.OrganizationDatabaseContext` (VD-S1-01). VD-S1-07 debe usarlo tras validar la membresía; denegar por defecto.
- Mantener `ApplicationModules.verify()`; si se crea un módulo nuevo, actualizar `ApplicationModulesTests`.

### Frontend

- VD-S1-09: login, selección de organización y aceptación de invitación sobre la aplicación Angular 22.3.0 existente.
- VD-S1-10: shell con sidebar colapsable y navegación por rol; el panel IA solo como contenedor bajo demanda.
- No configurar interceptores, proxy ni credenciales hasta resolver P-1. Los *guards* no sustituyen la autorización del backend.

### Infraestructura

- ✔ Roles separados (VD-S1-01): `docker/postgres/initdb/10-create-roles.sh` crea `vernudesk_owner` y `vernudesk_app`; `.env.example` documenta `DB_ADMIN_*`, `DB_OWNER_*` y `DB_APP_*`. Los volúmenes locales anteriores deben recrearse (ver README).
- Documentar en `.env.example` solo variables nuevas no sensibles.

### Documentación

- ADR de estrategia de autenticación web (VD-S1-05).
- ✔ [ADR-0003](docs/adr/0003-roles-de-base-de-datos-y-rls.md) — roles de BD, contexto de organización y RLS.
- Matriz de permisos versionada (P-13) y descripción de la alternativa D (P-17).
- Actualizar README y [docs/ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) si cambian variables o pasos de arranque.

## 4. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-15 — mecanismo UUID v7 | VD-S1-02 | Resuelto provisionalmente con `public.uuid_generate_v7()` (ADR-0003) |
| P-12 — nombre/ubicación del esquema RBAC | VD-S1-03 | Requiere decisión del responsable |
| P-13 — matriz de permisos | VD-S1-03, VD-S1-07 | Requiere decisión del responsable |
| P-1 — estrategia de autenticación web | VD-S1-05 y siguientes | Requiere decisión antes de VD-S1-05 |
| P-5 — mecanismo de alta de organizaciones | VD-S1-04 | Flujo decidido (VD-023); falta el mecanismo |
| P-17 — descripción de la alternativa D | VD-S1-10 | El diseño no está en el repositorio |
| P-11 — alcance MVP del diseño de datos v1.0 | Alcance del sprint | No bloquea VD-S1-01 ni VD-S1-02 |

**Sin bloqueo para empezar:** VD-S1-02.

## 5. Criterios de aceptación del sprint

- [ ] La misma cuenta es `AGENT` en Organización A y `CUSTOMER` en Organización B.
- [ ] No accede a una organización a la que no pertenece.
- [ ] La invitación válida crea membresía y la usada o expirada se rechaza.
- [ ] Desactivar una membresía retira acceso sin borrar la cuenta global.
- [ ] Una organización no puede tener dos propietarios activos.
- [ ] Con el rol de aplicación, RLS impide acceder a filas de otra organización y no devuelve filas sin contexto.
- [ ] Un rol de plataforma no concede acceso a datos privados de las organizaciones.
- [ ] Si se eligen cookies de sesión, la protección CSRF queda probada.

## 6. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas unitarias; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos).
- [ ] Migraciones Flyway versionadas, probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio.

## 7. Registro y bloqueos

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-01 | Sprint 0 cerrado con clon limpio; historial y pruebas en [SPRINT_0_CIERRE.md](docs/SPRINT_0_CIERRE.md) | Backend JDK 24 y 21, PostgreSQL/Flyway, salud, Angular `npm ci`, build y tests: PASÓ | VD-S1-02 |
| 2026-12-01 | Documentada la puesta en marcha local en [ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) | Revisión de comandos y configuración; servidores no reiniciados en esta tarea | VD-S1-02 |
| 2026-12-01 | Actualizadas en [BRAND_GUIDELINES.md](docs/BRAND_GUIDELINES.md) las referencias de marca a `frontend/public/brand/` y `/brand/` | Búsqueda sin rutas antiguas; build Angular y copia de `brand/favicon.svg`: PASÓ | VD-S1-02 |
| 2026-12-09 | Documentación central actualizada con las decisiones VD-021 a VD-031 y el diseño de datos v1.0; Sprint 1 replanificado (VD-S1-01, VD-S1-03, VD-S1-10) | Solo documentación; sin cambios de código. Pruebas: NO EJECUTADO (no aplica) | VD-S1-01 |
| 2026-12-09 | **VD-S1-01 completada** (antes VD-S1-08). Roles `vernudesk_owner`/`vernudesk_app` (script `docker/postgres/initdb/10-create-roles.sh`, Compose y `.env.example`); Flyway como dueño y backend como rol de aplicación; `V2__database_foundation.sql`; `OrganizationDatabaseContext`; `TestDatabase` para pruebas con los mismos roles; smoke tests pasan a usar PostgreSQL y se elimina el perfil `test`; ADR-0003 | Ver tabla de evidencias | VD-S1-02 |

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

## 8. Siguiente acción única

**VD-S1-02 — modelar identidad y organizaciones.** Revisar [docs/database/modules/IDENTITY.md](docs/database/modules/IDENTITY.md), [docs/database/modules/ORGANIZATIONS.md](docs/database/modules/ORGANIZATIONS.md), el diccionario de datos y [ADR-0003](docs/adr/0003-roles-de-base-de-datos-y-rls.md). Proponer `V3__…` con `identity.users` (correo normalizado y único), `organizations.organizations`, `organizations.organization_memberships` (rol `OWNER/ADMIN/AGENT/CUSTOMER` con `CHECK`, estado, `UNIQUE (organization_id, user_id)`, `UNIQUE (organization_id, id)` y un solo `OWNER` activo) y `organizations.organization_invitations` (`token_hash` único, expiración, estado y una invitación pendiente por correo y organización). Claves `DEFAULT public.uuid_generate_v7()` y RLS en las tablas con `organization_id`. Pruebas de restricciones y RLS desde BD vacía, y `ApplicationModules.verify()`. Decidir si se incorpora Spring Data JPA en esta historia. Las tablas RBAC (VD-S1-03) dependen de P-12/P-13 y no entran aquí.
