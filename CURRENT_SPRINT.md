# VernuDesk — Sprint actual

> **Sprint:** 1 — Identidad global, organizaciones y autorización
> **Estado:** PLANIFICADO (ninguna historia iniciada)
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
- La estrategia de autenticación web sigue **pendiente** para VD-S1-02 (P-1). Sesión con cookie y CSRF es una recomendación, no una decisión ratificada.
- Application Shell aprobado (VD-031): alternativa D, sidebar colapsable, experiencia por rol y panel IA bajo demanda.

**Fuera de este sprint salvo confirmación (P-11):** equipos, clientes y empresas externas, transferencia de propiedad, feature flags, perfiles extendidos, sesiones/dispositivos persistentes y módulo `audit` (P-16).

## 2. Backlog del Sprint 1

Orden recomendado: 08 → 01 → 09 → 06 → 02 → 03 → 04 → 05 → 07 → 10.

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S1-08` | P0 | BD, INFRA, BE | Fundación de BD: esquemas, rol de migraciones y rol de aplicación sin `SUPERUSER`/`BYPASSRLS`, contexto de tenant por transacción, UUID v7 y prueba de RLS entre dos organizaciones | Sprint 0; P-15 | Pendiente |
| `VD-S1-01` | P0 | BD, BE | `User`, `Organization`, `OrganizationMembership` y `OrganizationInvitation` con migración y restricciones; roles `OWNER/ADMIN/AGENT/CUSTOMER`; propietario único | VD-S1-08 | Pendiente |
| `VD-S1-09` | P0 | BD, BE, DOC | Catálogo RBAC por ámbito, seeds de roles predefinidos y roles de plataforma | VD-S1-01; P-12, P-13 | Pendiente; bloqueada por P-12/P-13 |
| `VD-S1-06` | P0 | BE | Alta privada de organizaciones por el operador e invitación del primer propietario o administrador | VD-S1-01, VD-S1-09; P-5 | Pendiente |
| `VD-S1-02` | P0 | BE, DOC | Autenticación, cierre de sesión y ADR de estrategia web | VD-S1-01; P-1 | Pendiente; bloqueada por P-1 |
| `VD-S1-03` | P0 | BE | Consulta de organizaciones y rol de la cuenta autenticada | VD-S1-02 | Pendiente |
| `VD-S1-04` | P0 | BE, BD | Validación de membresía activa y permiso en cada operación empresarial; fijar contexto RLS | VD-S1-02, VD-S1-08, VD-S1-09 | Pendiente |
| `VD-S1-05` | P0 | BE | Invitaciones de un solo uso con expiración | VD-S1-01, VD-S1-04 | Pendiente |
| `VD-S1-07` | P1 | FE | UI Angular mínima de login, organización e invitación | VD-S1-02, VD-S1-03, VD-S1-05 | Pendiente; esqueleto Angular creado |
| `VD-S1-10` | P1 | FE, DOC | Application Shell mínimo (VD-031), sin funcionalidad IA | VD-S1-03; P-17 | Pendiente; bloqueada por P-17; ubicación en este sprint por confirmar |

## 3. Actividades por área

### Base de datos

- Migraciones nuevas desde `V2__…`; **no** usar `V001__…` (Flyway lo trataría como la versión de `V1__bootstrap.sql`).
- Esquemas `identity` y `organizations`, y el esquema RBAC cuando se resuelva P-12 (`authorization` es palabra reservada).
- `UNIQUE (organization_id, id)` en entidades de organización; membresía única `(organization_id, user_id)`; correo global normalizado y único; `token_hash` de invitación único y como máximo una invitación pendiente por correo y organización.
- Políticas RLS (`ENABLE` + `FORCE`) en tablas con `organization_id`; pruebas con el rol de aplicación.
- Pruebas de migración desde BD vacía con Testcontainers.

### Backend

- Entidades y repositorios dentro de `identity/internal` y `organizations/internal`; contratos públicos mínimos en el paquete raíz.
- Incorporar las dependencias que las historias requieran (Spring Data JPA, Spring Security) verificando compatibilidad con Spring Boot 4.2.0; hoy el backend usa `spring-boot-starter-jdbc`.
- Contexto de organización por transacción para RLS; denegar por defecto.
- Mantener `ApplicationModules.verify()`; si se crea un módulo nuevo, actualizar `ApplicationModulesTests`.

### Frontend

- VD-S1-07: login, selección de organización y aceptación de invitación sobre la aplicación Angular 22.3.0 existente.
- VD-S1-10: shell con sidebar colapsable y navegación por rol; el panel IA solo como contenedor bajo demanda.
- No configurar interceptores, proxy ni credenciales hasta resolver P-1. Los *guards* no sustituyen la autorización del backend.

### Infraestructura

- `compose.yaml` y la configuración del backend deben separar el usuario propietario de las migraciones del usuario de aplicación (VD-S1-08). La imagen actual crea `DB_USER` como superusuario, que se salta RLS.
- Documentar en `.env.example` solo variables nuevas no sensibles.

### Documentación

- ADR de estrategia de autenticación web (VD-S1-02).
- ADR recomendado para RLS/roles de BD y esquemas por dominio (o consolidación de `docs/database/adr/`).
- Matriz de permisos versionada (P-13) y descripción de la alternativa D (P-17).
- Actualizar README y [docs/ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) si cambian variables o pasos de arranque.

## 4. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-15 — mecanismo UUID v7 (PostgreSQL 17 no trae `uuidv7()`) | VD-S1-08, VD-S1-01 | Decidible dentro de VD-S1-08 con una solución mínima documentada |
| P-12 — nombre/ubicación del esquema RBAC | VD-S1-09 | Requiere decisión del responsable |
| P-13 — matriz de permisos | VD-S1-09, VD-S1-04 | Requiere decisión del responsable |
| P-1 — estrategia de autenticación web | VD-S1-02 y siguientes | Requiere decisión antes de VD-S1-02 |
| P-5 — mecanismo de alta de organizaciones | VD-S1-06 | Flujo decidido (VD-023); falta el mecanismo |
| P-17 — descripción de la alternativa D | VD-S1-10 | El diseño no está en el repositorio |
| P-11 — alcance MVP del diseño de datos v1.0 | Alcance del sprint | No bloquea VD-S1-08 ni VD-S1-01 |

**Sin bloqueo para empezar:** VD-S1-08.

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
| 2026-12-01 | Sprint 0 cerrado con clon limpio; historial y pruebas en [SPRINT_0_CIERRE.md](docs/SPRINT_0_CIERRE.md) | Backend JDK 24 y 21, PostgreSQL/Flyway, salud, Angular `npm ci`, build y tests: PASÓ | VD-S1-01 |
| 2026-12-01 | Documentada la puesta en marcha local en [ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) | Revisión de comandos y configuración; servidores no reiniciados en esta tarea | VD-S1-01 |
| 2026-12-01 | Actualizadas en [BRAND_GUIDELINES.md](docs/BRAND_GUIDELINES.md) las referencias de marca a `frontend/public/brand/` y `/brand/` | Búsqueda sin rutas antiguas; build Angular y copia de `brand/favicon.svg`: PASÓ | VD-S1-01 |
| 2026-12-09 | Documentación central actualizada con las decisiones VD-021 a VD-031 y el diseño de datos v1.0; Sprint 1 replanificado (VD-S1-08, VD-S1-09, VD-S1-10) | Solo documentación; sin cambios de código. Pruebas: NO EJECUTADO (no aplica) | VD-S1-08 |

## 8. Siguiente acción única

**VD-S1-08 — fundación de base de datos.** Revisar [docs/database/MULTI_TENANCY.md](docs/database/MULTI_TENANCY.md), [docs/database/MIGRATION_STRATEGY.md](docs/database/MIGRATION_STRATEGY.md) y la configuración real (`compose.yaml`, `application*.properties`, `PostgreSqlIntegrationTests`). Proponer un plan mínimo que: separe el rol de migraciones del rol de aplicación sin `BYPASSRLS`; cree en `V2__…` los esquemas necesarios para el Sprint 1; fije el contexto de organización por transacción; decida y documente el mecanismo UUID v7 (P-15); y demuestre con Testcontainers (tabla creada solo en la prueba, no en las migraciones) que RLS aísla dos organizaciones, sin contexto no devuelve filas y el contexto no se filtra a otra transacción. No implementar autenticación, endpoints ni pantallas de otras historias.
