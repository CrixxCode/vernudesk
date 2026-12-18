# ADR-0008: Alta de organizaciones por el operador de plataforma

- **Fecha:** 2026-12-18
- **Estado:** Aceptado (opción C aprobada por el responsable el 2026-12-18; VD-038, resuelve P-5). Implementado en `VD-S1-04`.
- **Decisiones relacionadas:** VD-023 (roles de plataforma y flujo de alta), VD-036 y [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md) (permisos `tenants:*`; la organización nace `ACTIVE`), VD-037 y [ADR-0007](0007-aceptacion-de-invitaciones-y-contexto-rls.md) (invitaciones y la primera excepción al contexto RLS), [ADR-0003](0003-roles-de-base-de-datos-y-rls.md) y [ADR-0004](0004-modelo-de-identidad-y-organizaciones.md) (RLS y modelo de organizaciones).

## Contexto

VD-023 fijó el flujo: el operador de VernuDesk crea la organización e invita a su primer propietario o administrador, sin acceso a los datos privados de la organización. Faltaba el mecanismo (P-5). Se compararon tres opciones con el responsable:

| Opción | Resumen |
|---|---|
| A. *Seed* SQL | Un script inserta la organización y la invitación. |
| B. Comando (CLI) | Un comando del backend usa los servicios del dominio. |
| **C. API interna** | Endpoints protegidos por los permisos de plataforma que ya existen en la matriz v1. |

Además, `organizations.organizations`, `organization_memberships` y `organization_invitations` tienen RLS. El operador no es miembro, así que la regla de AGENTS.md («fijar el contexto solo tras validar la membresía») le impide crear la organización y su primera invitación. ADR-0007 recoge la única excepción vigente y exige un ADR para cualquier otra.

## Decisión

1. **API interna, sin pantalla por ahora.** Dos endpoints con sesión y CSRF, como el resto de la API:
   - `POST /api/platform/organizations` (`tenants:create`): crea la organización con `slug` y `name`, ya `ACTIVE` (ADR-0006, respuesta 6). El operador no obtiene membresía. Un `slug` repetido responde `409`.
   - `POST /api/platform/organizations/{id}/first-admin-invitation` (`tenants:invite_first_admin`): invita con rol `OWNER` o `ADMIN` (cualquier otro, `400`). Solo mientras la organización no tenga un `OWNER` ni un `ADMIN` activos (`409`); después invitan sus miembros (VD-S1-08). La invitación queda con `invited_by_membership_id` nulo, como ya preveía ADR-0004, y se acepta por el flujo normal de ADR-0007.
2. **Autorización de plataforma.** `PlatformAccess` comprueba, con la cuenta de la sesión, que alguno de sus roles de plataforma concede el permiso (`403` si no). El catálogo y `platform_user_roles` no tienen RLS (ADR-0006). Un permiso de plataforma nunca satisface `OrganizationAccess`: el operador recibe `404` al pedir los datos de la organización que acaba de crear.
3. **Segunda excepción al contexto RLS sin membresía.** `PlatformOrganizations` fija el contexto de la organización **después** de comprobar el permiso de plataforma y solo para:
   - insertar la organización nueva (la política exige el contexto de su propio `id`);
   - comprobar que existe y está `ACTIVE`, que no tiene `OWNER` ni `ADMIN` activos y que el invitado no es ya miembro;
   - revocar las invitaciones pendientes emitidas antes por el operador e insertar la nueva.

   Las respuestas solo contienen los metadatos de la organización y la invitación emitida, nunca miembros ni otros datos privados.
4. **Reemisión.** Una nueva primera invitación revoca las pendientes que emitió el operador (por ejemplo, tras un error en la dirección). Así solo hay una primera invitación viva y no pueden aceptarse dos propietarios.
5. **Asignación del rol de operador.** No forma parte de este mecanismo: sigue haciéndose solo con el rol dueño de la base de datos (migración o SQL manual), como establece ADR-0006. La demo local trae `operator@demo.vernudesk.test`.

## Alternativas consideradas

| Alternativa | Por qué no se eligió |
|---|---|
| A. *Seed* SQL | Se salta las reglas del dominio y los permisos de plataforma; no es un flujo real ni demostrable. |
| B. Comando (CLI) | Reutiliza el dominio sin exponer HTTP, pero deja sin uso los permisos `tenants:*` y solo sirve a quien accede al servidor. Queda como alternativa si la API resulta excesiva. |
| Función `SECURITY DEFINER` o política RLS para el operador | Saltarse o ampliar RLS para un rol entero es más superficie que fijar el contexto de una organización concreta tras comprobar el permiso. |
| Endpoint único que cree e invite a la vez | Mezcla dos permisos distintos de la matriz y complica reintentar la invitación sin recrear la organización. |
| Listado de organizaciones (`tenants:read`) en esta historia | No lo exige VD-S1-04 y necesita leer todas las organizaciones bajo RLS; se decidirá cuando haga falta. |

## Consecuencias

**Positivas:** VD-023 queda implementado con los permisos de plataforma de la matriz v1; el operador no obtiene membresía ni datos; la primera invitación reutiliza el flujo y las garantías de ADR-0007; demostrable desde Swagger UI con la cuenta de operador de la demo.

**Negativas / riesgos aceptados:**
- Segunda excepción a la regla de contexto RLS, acotada a `PlatformOrganizations` y documentada en AGENTS.md.
- El operador ve el token de la primera invitación hasta que exista correo saliente (mismo riesgo que VD-037, hasta P-3).
- Una organización cuyo primer responsable es `ADMIN` no tiene `OWNER` y ese `ADMIN` no puede nombrar más administradores (ADR-0006, pregunta 2). La transferencia o asignación posterior de la propiedad sigue fuera del MVP (P-11).
- Sin pantalla de operador ni listado de organizaciones: el operador guarda el `id` devuelto al crear.
- Sin auditoría todavía (VD-029, P-16): estas acciones deberán auditarse cuando exista el módulo `audit`.

## Validación

`PlatformOrganizationsIntegrationTests` (9), con el rol de aplicación y Testcontainers:

- el operador crea una organización `ACTIVE`, sin membresía, y recibe `404` al leer la organización o sus miembros;
- sin permiso de plataforma `403` (también un `OWNER` de otra organización), anónimo `401` y sin CSRF `403`;
- `slug` repetido `409`; `slug` o nombre inválidos `400`;
- el primer `OWNER` acepta por el flujo normal y, a partir de ahí, el operador recibe `409`;
- la primera invitación admite `ADMIN` pero no `AGENT` ni `CUSTOMER` (`400`);
- reemitir revoca la invitación anterior (su enlace deja de valer);
- organización suspendida o inexistente `404`; con un `ADMIN` activo `409`;
- un miembro no puede usar el endpoint del operador (`403`).
