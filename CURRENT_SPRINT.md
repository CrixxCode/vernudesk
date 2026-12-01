# VernuDesk — Sprint actual

> **Sprint:** 1 — Identidad global, organizaciones y autorización
> **Estado:** PLANIFICADO
> **Última actualización:** 2026-12-01
> **Sprint anterior:** [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Objetivo:** una cuenta opera en dos organizaciones con roles distintos sin acceso cruzado.

## Alcance y decisiones vigentes

- Una identidad global puede pertenecer a varias organizaciones; cada membresía tiene rol y estado propios.
- Los roles del MVP son `ADMIN`, `AGENT` y `CUSTOMER`; los clientes se incorporan mediante invitación.
- La autorización de recursos empresariales se verificará en Spring Boot por identidad, organización, membresía activa y recurso.
- La estrategia de autenticación web sigue pendiente para VD-S1-02. Sesión con cookie y CSRF es una recomendación, no una decisión ratificada.
- El esqueleto Angular ya existe, pero las pantallas de login, selección de organización e invitación de VD-S1-07 siguen pendientes.

## Backlog del Sprint 1

| Historia | Prioridad | Resultado esperado | Estado |
|---|---|---|---|
| `VD-S1-01` | P0 | Modelo `User`, `Organization`, `OrganizationMembership` y `OrganizationInvitation` con migración y restricciones | Pendiente |
| `VD-S1-02` | P0 | Autenticación, cierre de sesión y ADR de estrategia web | Pendiente |
| `VD-S1-03` | P0 | Consulta de organizaciones y rol de la cuenta autenticada | Pendiente |
| `VD-S1-04` | P0 | Validación de membresía activa en cada operación empresarial | Pendiente |
| `VD-S1-05` | P0 | Invitaciones de un solo uso con expiración | Pendiente |
| `VD-S1-06` | P0 | Alta privada inicial de organizaciones | Pendiente |
| `VD-S1-07` | P1 | UI Angular mínima de login, organización e invitación | Pendiente; esqueleto creado |

## Criterios de aceptación del sprint

- [ ] La misma cuenta tiene roles distintos en dos organizaciones.
- [ ] No accede a una organización a la que no pertenece.
- [ ] La invitación válida crea membresía y la usada o expirada se rechaza.
- [ ] Desactivar una membresía retira acceso sin borrar la cuenta global.
- [ ] Si se eligen cookies de sesión, la protección CSRF queda probada.

## Registro y bloqueos

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-01 | Sprint 0 cerrado con clon limpio; historial y pruebas en [SPRINT_0_CIERRE.md](docs/SPRINT_0_CIERRE.md) | Backend JDK 24 y 21, PostgreSQL/Flyway, salud, Angular `npm ci`, build y tests: PASÓ | VD-S1-01 |
| 2026-12-01 | Documentada la puesta en marcha local en [ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) | Revisión de comandos y configuración; servidores no reiniciados en esta tarea | VD-S1-01 |
| 2026-12-01 | Actualizadas en [BRAND_GUIDELINES.md](docs/BRAND_GUIDELINES.md) las referencias de marca a `frontend/public/brand/` y `/brand/` | Búsqueda sin rutas antiguas; build Angular y copia de `brand/favicon.svg`: PASÓ | VD-S1-01 |

**Bloqueos actuales:** ninguno para VD-S1-01. Las decisiones de proveedor de IA, correo y almacenamiento no afectan esta historia.

## Siguiente acción única

**VD-S1-01 — modelar identidad y organizaciones.** Revisar las restricciones de VD-009 a VD-011 en `docs/VERNUDESK_DECISIONES_TECNICAS.md` y la estructura real del backend. Diseñar el mínimo esquema con correo global normalizado y único, membresía única por `(user_id, organization_id)`, rol y estado independientes e invitación con expiración. Añadir una migración Flyway nueva y pruebas de persistencia desde PostgreSQL vacío; mantener las entidades en sus módulos propietarios y ejecutar `ApplicationModules.verify()`. No implementar autenticación, endpoints ni pantallas de VD-S1-02 a VD-S1-07 en esta historia.
