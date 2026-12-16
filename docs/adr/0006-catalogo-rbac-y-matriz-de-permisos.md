# ADR-0006: Catálogo RBAC y matriz de permisos v1

- **Fecha:** 2026-12-09
- **Estado:** Aceptado (aprobado por el responsable el 2026-12-09 con las siete recomendaciones; VD-036). Resuelve P-12 y P-13. Implementado en `VD-S1-03` (`V5__rbac_catalog.sql`); la evaluación de permisos (sección 5) corresponde a `VD-S1-07`.
- **Decisiones relacionadas:** VD-021 (roles organizacionales), VD-022 (RBAC por ámbito), VD-023 (roles de plataforma), VD-024 (módulos), VD-025/VD-026 (RLS y esquemas por dominio), VD-027 (UUID v7), [ADR-0004](0004-modelo-de-identidad-y-organizaciones.md) (rol provisional como código); referencia de diseño en [`database/RBAC.md`](../database/RBAC.md) y [`database/modules/AUTHORIZATION.md`](../database/modules/AUTHORIZATION.md).

## Contexto

VD-022 exige un catálogo de roles, permisos (`resource:action`) y su relación, separado por ámbito `PLATFORM`/`ORGANIZATION`, y una matriz de permisos versionada antes de implementar la autorización. Faltan dos decisiones:

- **P-12:** dónde viven las tablas y qué módulo las posee. El diseño de datos propone el esquema `authorization`, que es palabra reservada en PostgreSQL, y un módulo `authorization` que no figura entre los nueve de VD-024.
- **P-13:** qué permisos tiene cada rol organizacional y de plataforma.

Estado actual (ADR-0004): `organization_memberships.role` y `organization_invitations.role` guardan el código del rol (`OWNER`, `ADMIN`, `AGENT`, `CUSTOMER`) con un `CHECK`. Ningún endpoint comprueba roles todavía.

## Propuesta

### 1. Ubicación (P-12): tablas en el esquema `organizations`, propiedad del módulo `organizations`

El catálogo se crea en el esquema `organizations` y lo posee el módulo `organizations`, que ya es responsable de membresías, roles e invitaciones y de la «verificación de membresía/rol/contexto» (tabla de módulos de [`VERNUDESK_CONTEXT.md`](../VERNUDESK_CONTEXT.md)). Las acciones del operador de plataforma en el MVP (crear organizaciones e invitar a su primer responsable, VD-023) también pertenecen a ese dominio.

- No se crea un décimo módulo y VD-024 no cambia.
- Las claves foráneas de membresías e invitaciones hacia el catálogo quedan dentro del mismo esquema.
- El resto de módulos (`tickets`, `knowledge`, `assistant`) ya dependen de `organizations` y consultarán permisos a través de su API pública.

Tablas:

| Tabla | Contenido | RLS | Permisos del rol de aplicación |
|---|---|---|---|
| `organizations.roles` | `id`, `scope`, `code`, `name`, `is_system` | No (catálogo global) | Solo `SELECT` |
| `organizations.permissions` | `id`, `scope`, `code`, `description` | No | Solo `SELECT` |
| `organizations.role_permissions` | `role_id`, `permission_id`, `scope` | No | Solo `SELECT` |
| `organizations.platform_user_roles` | `user_id`, `role_id`, `role_scope`, `granted_at` | No (asignación global) | Solo `SELECT` |

El catálogo solo cambia mediante migraciones (rol dueño). Las asignaciones de plataforma, hasta que se decida el mecanismo (P-5), también: el rol de aplicación no puede concederse privilegios de operador.

### 2. Integridad

- `UNIQUE (scope, code)` en roles y permisos; claves primarias UUID v7 (VD-027).
- **Mismo ámbito garantizado por la base de datos:** `role_permissions` lleva la columna `scope` y dos claves foráneas compuestas, `(role_id, scope)` hacia `roles (id, scope)` y `(permission_id, scope)` hacia `permissions (id, scope)`. No se puede asignar un permiso de plataforma a un rol de organización ni al revés.
- **Membresías e invitaciones conservan el código del rol** y ganan una columna constante `role_scope = 'ORGANIZATION'` con clave foránea compuesta `(role_scope, role)` hacia `roles (scope, code)`. Sustituye al `CHECK` actual sin migrar datos ni cambiar entidades JPA (opción ya prevista en ADR-0004). El índice de propietario único sigue igual.
- `platform_user_roles` igual: `role_scope = 'PLATFORM'` constante y clave foránea compuesta hacia `roles (id, scope)`.

Boceto de la migración `V5` (ilustrativo, se escribirá y probará en `VD-S1-03`):

```sql
CREATE TABLE organizations.roles (
    id        uuid        NOT NULL DEFAULT public.uuid_generate_v7(),
    scope     varchar(20) NOT NULL,
    code      varchar(50) NOT NULL,
    name      varchar(100) NOT NULL,
    is_system boolean     NOT NULL DEFAULT true,
    CONSTRAINT pk_roles PRIMARY KEY (id),
    CONSTRAINT uq_roles_scope_code UNIQUE (scope, code),
    CONSTRAINT uq_roles_id_scope UNIQUE (id, scope),
    CONSTRAINT ck_roles_scope CHECK (scope IN ('PLATFORM', 'ORGANIZATION'))
);
-- permissions: misma forma (id, scope, code, description).
-- role_permissions (role_id, permission_id, scope) con FK compuestas (role_id, scope) y (permission_id, scope).

ALTER TABLE organizations.organization_memberships
    ADD COLUMN role_scope varchar(20) NOT NULL DEFAULT 'ORGANIZATION'
        CONSTRAINT ck_organization_memberships_role_scope CHECK (role_scope = 'ORGANIZATION'),
    ADD CONSTRAINT fk_organization_memberships_role
        FOREIGN KEY (role_scope, role) REFERENCES organizations.roles (scope, code),
    DROP CONSTRAINT ck_organization_memberships_role;
-- Igual para organization_invitations.

REVOKE INSERT, UPDATE, DELETE ON organizations.roles, organizations.permissions,
    organizations.role_permissions, organizations.platform_user_roles FROM ${app-role};
```

Las *seeds* de roles, permisos y relaciones van en la misma migración, idempotentes (`ON CONFLICT DO NOTHING`).

### 3. Matriz de permisos v1 (P-13)

**Ámbito `ORGANIZATION`.** Cada permiso solo vale en la organización de la membresía; nunca se suman permisos de varias organizaciones (VD-010).

| Permiso | Para qué | Historia | OWNER | ADMIN | AGENT | CUSTOMER |
|---|---|---|:-:|:-:|:-:|:-:|
| `organization:read` | Ver los datos básicos de la organización | S1-07 | ✔ | ✔ | ✔ | ✔ |
| `members:read` | Listar miembros (p. ej., agentes asignables) | S1-07, S2-03 | ✔ | ✔ | ✔ | — |
| `members:manage` | Cambiar el rol y desactivar membresías `AGENT` y `CUSTOMER` | S1-07+ | ✔ | ✔ | — | — |
| `members:manage_admins` | Lo mismo sobre membresías `ADMIN`, y conceder ese rol | S1-07+ | ✔ | — ² | — | — |
| `invitations:read` | Ver invitaciones pendientes | S1-08 | ✔ | ✔ | — | — |
| `invitations:manage` | Invitar y revocar invitaciones de `AGENT` y `CUSTOMER` | S1-08 | ✔ | ✔ | — ³ | — |
| `tickets:create` | Crear tickets como solicitante | S2-02 | ✔ | ✔ | ✔ | ✔ |
| `tickets:read_own` | Ver los tickets en los que es solicitante | S2-02 | — | — | — | ✔ |
| `tickets:read_all` | Ver todos los tickets de la organización | S2-02 | ✔ | ✔ | ✔ | — |
| `tickets:update` | Cambiar estado y prioridad | S2-03 | ✔ | ✔ | ✔ | — ⁴ |
| `tickets:assign` | Asignar a un agente de la organización | S2-03 | ✔ | ✔ | ✔ | — |
| `ticket_comments:create_public` | Comentar de forma pública | S2-04 | ✔ | ✔ | ✔ | ✔ |
| `ticket_comments:internal` | Leer y escribir notas internas | S2-04 | ✔ | ✔ | ✔ | — |
| `ticket_attachments:upload` | Adjuntar archivos | S2-05 | ✔ | ✔ | ✔ | ✔ |
| `ticket_attachments:download` | Descargar adjuntos | S2-05 | ✔ | ✔ | ✔ | ✔ |
| `knowledge:read_shared` | Leer contenido compartido con clientes | S3 | ✔ | ✔ | ✔ | ✔ |
| `knowledge:read_internal` | Leer contenido interno | S3 | ✔ | ✔ | ✔ | — |
| `knowledge:manage` | Crear, editar, publicar y borrar artículos y PDF | S3 | ✔ | ✔ | — | — |
| `assistant:use` | Usar el asistente | S4 | ✔ | ✔ | ✔ | ✔ |
| `dashboard:read` | Ver el dashboard de solicitudes | S5 | ✔ | ✔ | ✔ | — |
| `audit:read` | Consultar la auditoría | P-16 | ✔ | ✔ | — | — |

Notas: ² ³ ⁴ son preguntas abiertas (ver «Preguntas para el responsable»). `OWNER` tiene todo lo de `ADMIN` más `members:manage_admins`, como dice el contexto («tiene las capacidades del administrador»).

**Ámbito `PLATFORM`.** Un único rol, `PLATFORM_OPERATOR`:

| Permiso | Para qué | Historia |
|---|---|---|
| `tenants:create` | Crear organizaciones | S1-04 |
| `tenants:read` | Listar organizaciones (solo metadatos: nombre, *slug*, estado, fechas) | S1-04 |
| `tenants:invite_first_admin` | Invitar al primer `OWNER` o `ADMIN` de una organización que aún no lo tiene | S1-04 |

El prefijo `tenants` separa los permisos de plataforma de `organization:*` en código y registros. `PLATFORM_OPERATOR` **no** tiene ningún permiso de ámbito `ORGANIZATION` y la integridad del catálogo impide dárselo (VD-023). Se siembra la matriz v1 completa en `V5`: los permisos de funciones futuras no hacen nada hasta que una historia los use, y la matriz se revisa una sola vez.

### 4. Reglas de dominio que el permiso no sustituye

El permiso dice qué acción puede intentarse; el módulo dueño comprueba además el recurso concreto:

1. **Acceso al ticket primero:** cualquier acción sobre un ticket (comentar, adjuntar, descargar) exige poder leerlo: `tickets:read_all`, o `tickets:read_own` siendo su solicitante.
2. Un cliente nunca ve notas internas ni adjuntos de notas internas (`ticket_comments:internal`).
3. Solo se asigna a membresías `ACTIVE` con rol `AGENT`, `ADMIN` u `OWNER` de la misma organización.
4. La membresía `OWNER` no se cambia ni se desactiva con `members:manage`; el rol `OWNER` no se concede por invitación salvo con `tenants:invite_first_admin`. La transferencia de propiedad queda fuera hasta P-11.
5. Nadie modifica su propia membresía (evita autoescalado y bloqueos).
6. La recuperación del asistente se limita a lo que el usuario puede leer (`knowledge:read_shared` / `knowledge:read_internal`) **antes** de construir el contexto del modelo.

### 5. Evaluación en el backend (para `VD-S1-07`)

- El módulo `organizations` publica en su paquete raíz un contrato del tipo `OrganizationAccess.require(organizationId, permiso)` y las constantes de permisos (por ejemplo, un `enum` con los códigos).
- `require` hace **una consulta por petición**: membresía `ACTIVE` del usuario de la sesión, organización `ACTIVE` y permiso del rol. Si todo es correcto, fija el contexto RLS de la organización y devuelve el miembro (usuario, organización, rol, permisos) para las reglas de dominio.
- **Respuestas:** si la cuenta no es miembro activo, `404` (no revela si la organización existe); si es miembro sin el permiso, `403`.
- La organización llega en la ruta (`/api/organizations/{organizationId}/…`) y se valida siempre en el servidor.
- Sin caché por ahora: el catálogo solo cambia con migraciones y la consulta es pequeña. Si hiciera falta, se añadiría después sin cambiar el contrato.

## Alternativas consideradas

| Alternativa | Por qué no se propone |
|---|---|
| Módulo y esquema nuevos `access` (o `rbac`) | Añade un décimo módulo (cambia VD-024 y `ApplicationModulesTests`), claves foráneas entre esquemas para cada membresía e invitación y una dependencia más. Tiene sentido si los permisos de plataforma crecen (gobierno de datos, soporte); hoy son tres. Puede extraerse más adelante. |
| Tablas en el esquema `identity` | `identity` no depende de nadie y los roles de plataforma encajan allí, pero los roles organizacionales son del dominio `organizations` y las membresías tendrían que referenciar otro esquema. |
| Mantener el nombre `authorization` entre comillas | Obliga a citarlo en todo el SQL (problema señalado en VD-026 y P-12). |
| `role_id` (UUID) en membresías e invitaciones, como el diseño de datos | Requiere migrar datos, cambiar entidades y una unión para conocer el rol. Con roles predefinidos el código es estable y legible; la clave foránea compuesta da la misma integridad. |
| Matriz solo en código (sin tablas) | Contradice VD-022 y pierde la integridad referencial de los roles. |
| Permisos genéricos (`tickets:read`) y «solo los propios» por rol en el código | Esconde reglas de autorización en comprobaciones de rol; `tickets:read_own`/`read_all` las hace explícitas y comprobables. |
| Permisos muy granulares (`knowledge:create`, `knowledge:update`…) | Con roles fijos no aportan nada en el MVP; se pueden dividir después añadiendo permisos en una migración. |

## Consecuencias

**Positivas:** autorización explícita y comprobable por permiso; el ámbito lo garantiza la base de datos; el operador de plataforma no puede obtener acceso a datos de organizaciones; sin módulo nuevo; la migración de membresías no toca datos.

**Negativas / riesgos:**
- El catálogo queda en `organizations` aunque incluya roles de plataforma; si estos crecen, habrá que extraer un módulo.
- Cambiar la matriz exige una migración nueva y actualizar la versión de este documento (es lo que se busca con «versionada»).
- Las constantes Java y las *seeds* pueden divergir: lo evita una prueba que compare ambos.
- Las asignaciones de plataforma solo pueden hacerse con el rol dueño hasta resolver P-5.

## Validación prevista

- Migración `V5` desde BD vacía con Testcontainers; la membresía con rol inexistente o de otro ámbito se rechaza; el rol de aplicación no puede escribir en el catálogo ni en `platform_user_roles`.
- Prueba que compara la matriz sembrada con las constantes Java (rol → permisos), para que la matriz versionada y el código no diverjan.
- `VD-S1-07`: pruebas negativas por permiso (cliente sin `tickets:read_all`, agente sin `members:manage`…), cuenta ajena (`404`), membresía desactivada, organización no activa y operador de plataforma sin acceso a datos de organizaciones.

## Preguntas para el responsable

1. **P-12:** ¿tablas en el esquema `organizations` (propuesta) o módulo nuevo `access`?
2. **² ¿Puede un `ADMIN` gestionar a otros `ADMIN`?** Propuesta: no; solo el `OWNER` (`members:manage_admins`). Evita que un administrador nombre o retire a otros administradores. Si la organización empezó con un `ADMIN` invitado por el operador y sin `OWNER`, ese `ADMIN` no podrá crear más administradores hasta que exista un propietario.
3. **³ ¿Puede un `AGENT` invitar clientes?** Propuesta: no en el MVP. Se puede añadir más adelante dando `invitations:manage` limitado a `CUSTOMER`.
4. **⁴ ¿Puede un `CUSTOMER` cerrar o marcar como resuelto su propio ticket?** Propuesta: no en el MVP; lo hacen los agentes.
5. **Tickets creados por el personal:** la propuesta solo permite crearlos como solicitante. Crear «en nombre de» un cliente sería otro permiso. ¿Hace falta en el MVP?
6. **Organizaciones no activas:** la propuesta solo permite operar en organizaciones `ACTIVE` (como la regla provisional de `VD-S1-06`). ¿El operador crea la organización ya `ACTIVE` en `VD-S1-04`, o hace falta un acceso limitado en `PENDING`?
7. **Respuesta para no miembros:** ¿`404` (propuesta) o `403`?

## Respuestas del responsable (2026-12-09)

Se aceptan las siete recomendaciones:

1. Tablas en el esquema `organizations`, propiedad del módulo `organizations`.
2. Solo el `OWNER` gestiona membresías `ADMIN` (`members:manage_admins`).
3. Los `AGENT` no invitan en el MVP.
4. Los `CUSTOMER` no cierran ni resuelven sus tickets en el MVP.
5. El personal crea tickets solo como solicitante; no hay creación «en nombre de».
6. El operador crea las organizaciones ya `ACTIVE`; solo se opera en organizaciones `ACTIVE`.
7. `404` para quien no es miembro activo; `403` para el miembro sin el permiso.

## Implementación

- `VD-S1-03`: `V5__rbac_catalog.sql` (catálogo, *seeds* de la matriz v1 y claves foráneas de membresías e invitaciones), constantes `organizations.OrganizationPermission` y `organizations.PlatformPermission`, y `RbacCatalogIntegrationTests`.
- `VD-S1-07` (2026-12-16): contrato `organizations.OrganizationAccess` con `OrganizationMember`, `OrganizationNotFoundException` (`404`, *detail* fijo) y `OrganizationAccessDeniedException` (`403`); implementación `DatabaseOrganizationAccess` con una consulta bajo el contexto de usuario que, si autoriza, borra ese contexto y fija el de la organización. Exige una transacción ya abierta (`Propagation.MANDATORY`). Primeros usos: `GET /api/organizations/{id}` (`organization:read`) y `GET /api/organizations/{id}/members` (`members:read`). Pruebas: `OrganizationAccessIntegrationTests` y `DatabaseOrganizationAccessIntegrationTests`.
