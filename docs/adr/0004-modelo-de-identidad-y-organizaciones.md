# ADR-0004 — Modelo de identidad, organizaciones, membresías e invitaciones

- **Fecha:** 2026-12-09
- **Estado:** Aceptado (aprobado por el responsable el 2026-12-09; implementado en `VD-S1-02`). El rol se sigue guardando como código; desde `V5` (VD-036, [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md)) tiene clave foránea al catálogo RBAC en lugar del `CHECK` provisional.
- **Decisiones relacionadas:** VD-010, VD-011, VD-021, VD-023 y VD-025 a VD-027 en [`VERNUDESK_DECISIONES_TECNICAS.md`](../VERNUDESK_DECISIONES_TECNICAS.md); [ADR-0003](0003-roles-de-base-de-datos-y-rls.md); referencia de diseño en [`database/DATA_DICTIONARY.md`](../database/DATA_DICTIONARY.md), [`database/modules/IDENTITY.md`](../database/modules/IDENTITY.md), [`database/modules/ORGANIZATIONS.md`](../database/modules/ORGANIZATIONS.md) y [`database/RBAC.md`](../database/RBAC.md)

## Contexto

`VD-S1-02` necesita las tablas mínimas de identidad global, organizaciones, membresías e invitaciones. Varias cuestiones no están cerradas:

- **Catálogo RBAC:** `database/RBAC.md` asigna el rol con `role_id` hacia `authorization.roles`, pero ese catálogo pertenece a `VD-S1-03` y está bloqueado por P-12 (nombre del esquema) y P-13 (matriz de permisos).
- **Consultas sobre varias organizaciones:** con el patrón de ADR-0003 (una organización por transacción), la RLS impediría que el backend listara las organizaciones de una cuenta (`VD-S1-06`) o comprobara una membresía antes de fijar el contexto (`VD-S1-07`, AGENTS.md §6).

## Decisión

Migración [`V3__identity_and_organizations.sql`](../../backend/src/main/resources/db/migration/V3__identity_and_organizations.sql):

1. **`identity.users`** es global y no tiene `organization_id` ni RLS, porque el backend busca cuentas por correo antes de conocer la organización (inicio de sesión e invitaciones).
   - `email_normalized` es único y una restricción `CHECK` exige que esté en minúsculas y sin espacios en los extremos.
   - `status` admite `ACTIVE` y `DISABLED`.
   - Las credenciales se modelarán con `VD-S1-05` (P-1).
2. **`organizations.organizations`:**
   - `slug` es único, en minúsculas, con dígitos y guiones, y de 63 caracteres como máximo.
   - `status` admite `PENDING`, `ACTIVE`, `SUSPENDED`, `ARCHIVED` y `PENDING_DELETION`, como `database/modules/ORGANIZATIONS.md`.
   - El `id` de la fila es el identificador de organización que usa el contexto de RLS.
3. **`organizations.organization_memberships`:**
   - Restricciones `UNIQUE (organization_id, user_id)` y `UNIQUE (organization_id, id)`, y claves foráneas hacia la organización y hacia `identity.users`.
   - `status` admite `ACTIVE` y `DISABLED`.
   - **Rol provisional:** se guarda como código (`OWNER`, `ADMIN`, `AGENT`, `CUSTOMER`) con `CHECK`. Cuando exista el catálogo de `VD-S1-03` se migrará a `role_id`, o se añadirá una clave foránea sobre el código, siguiendo expand–migrate–contract.
   - **Propietario único:** un índice único parcial sobre `organization_id` con la condición `role = 'OWNER' AND status = 'ACTIVE'` impide dos propietarios activos en la misma organización.
4. **`organizations.organization_invitations`:**
   - Se guarda `token_hash` (`bytea` de 32 bytes, pensado para SHA-256) y nunca el token. Es único en toda la tabla.
   - Como máximo una invitación `PENDING` por correo y organización (índice único parcial).
   - `status` admite `PENDING`, `ACCEPTED`, `REVOKED` y `EXPIRED`. `accepted_at` tiene valor solo si el estado es `ACCEPTED`, y `expires_at` debe ser posterior a `created_at`.
   - `invited_by_membership_id` es nulo cuando el operador invita al primer propietario o administrador (VD-023). En otro caso, una clave foránea compuesta `(organization_id, invited_by_membership_id)` obliga a que sea una membresía de la misma organización.
5. **RLS en las tres tablas de `organizations`:**
   - Todas tienen `ENABLE` y `FORCE`, con la política de ADR-0003 sobre `public.current_organization_id()`. Para `organizations.organizations` la condición se aplica a `id`.
   - **Contexto de usuario, nuevo:** `public.current_user_id()` lee `app.current_user_id`, que el backend fija por transacción con `set_config(..., true)` para la cuenta autenticada.
   - Dos políticas **solo de lectura** usan ese contexto:
     - `organization_memberships_own_read`: la cuenta ve sus propias membresías en cualquier estado;
     - `organizations_member_read`: ve las organizaciones en las que su membresía está activa.
   - Toda escritura sigue exigiendo el contexto de organización. Las invitaciones no son visibles con el contexto de usuario.

## Desviaciones respecto a `docs/database/`

| Diseño de referencia | Implementado | Motivo |
|---|---|---|
| `memberships.role_id` e `invitations.role_id` hacia `authorization.roles` | Columna `role` con `CHECK` | El catálogo RBAC depende de P-12/P-13 (VD-S1-03). Es provisional y reversible |
| `organizations.owner_user_id` | Sin columna. El propietario se deriva de la membresía `OWNER` activa | Evita dos fuentes de verdad; el índice parcial garantiza la unicidad |
| `ticket_code_prefix`, `logo_object_id`, colores y `deleted_at` en `organizations` | No incluidos | Pertenecen a sprints posteriores o están pendientes de P-11 |
| `job_title`, `display_name`, `work_phone`, `timezone` y `joined_at` en membresías | No incluidos | Perfil laboral fuera del alcance (P-11). `created_at` registra el alta |
| `user_profiles`, credenciales, sesiones, `organization_settings` y demás tablas de los módulos | No creadas | Solo se crean las tablas de la historia en curso |

## Alternativas consideradas

- **Crear ya `authorization.roles` con los cuatro roles:** descartada; adelanta P-12/P-13 y el esquema `authorization` usa una palabra reservada.
- **Dejar membresías y organizaciones sin RLS:** descartada; contradice VD-025.
- **Fijar el contexto de organización antes de validar la membresía:** descartada; contradice AGENTS.md §6.
- **Funciones `SECURITY DEFINER` para las consultas entre organizaciones:** descartada por ahora; `FORCE` también se aplica al dueño, y una función de este tipo concentra privilegios en un punto difícil de revisar.
- **`citext` para el correo:** descartada; obliga a crear una extensión. La normalización se exige con `CHECK`.

## Consecuencias

- **Positivas:**
  - La base de datos garantiza el propietario único, la membresía única, el correo único, que una invitación pendiente no se duplique y que no haya referencias entre organizaciones.
  - El backend puede listar las organizaciones de una cuenta y comprobar una membresía sin fijar antes el contexto de organización.
- **Negativas y riesgos:**
  - Como ocurre con el contexto de organización, el rol de aplicación puede fijar cualquier `app.current_user_id`. Solo debe fijarse a partir de la identidad autenticada (`VD-S1-05`/`VD-S1-07`).
  - **Aceptación de invitaciones (`VD-S1-08`):** quien acepta todavía no es miembro y una búsqueda solo por `token_hash` no ve la fila. La historia deberá decidir cómo localizarla, por ejemplo con la organización o el identificador en el enlace y el contexto fijado únicamente para la aceptación. *(Resuelto el 2026-12-16 en [ADR-0007](0007-aceptacion-de-invitaciones-y-contexto-rls.md): organización y token en el enlace.)*
  - **Caducidad de invitaciones:** el estado `EXPIRED` no cambia solo. Mientras una invitación caducada siga en `PENDING`, impide crear otra para el mismo correo; el backend debe marcarla como caducada o revocarla antes de invitar de nuevo.
  - Leer `identity.users` no requiere ningún contexto. El backend no debe exponer el listado de usuarios.

## Validación

- `UserSchemaIntegrationTests` (5 pruebas): UUID v7 y estado por defecto, lectura sin contexto, correo duplicado, correo sin normalizar o inválido, nombre vacío y estado desconocido.
- `OrganizationSchemaIntegrationTests` (17 pruebas, con el rol de aplicación):
  - la misma cuenta es `AGENT` en A y `CUSTOMER` en B;
  - membresía duplicada, rol o estado desconocidos y usuario inexistente;
  - propietario único, incluida la sustitución tras desactivar al anterior;
  - formato y unicidad del slug;
  - invitación pendiente única y unicidad y longitud de `token_hash`;
  - quien invita debe pertenecer a la misma organización;
  - coherencia entre `ACCEPTED` y `accepted_at`, caducidad y rol de la invitación;
  - aislamiento por organización, ninguna fila sin contexto y rechazo de escrituras en otra organización;
  - el contexto de usuario solo muestra las membresías propias y las organizaciones activas, no permite escribir y no sobrevive a la transacción.
- `PostgreSqlIntegrationTests`:
  - Flyway aplica V1, V2 y V3 con el rol dueño;
  - las tablas pertenecen al dueño y el rol de aplicación no tiene `TRUNCATE`;
  - toda tabla del esquema `organizations` tiene `ENABLE` y `FORCE ROW LEVEL SECURITY`.
