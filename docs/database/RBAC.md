# RBAC — roles y permisos

## Principio

VernuDesk mantiene dos ámbitos de autorización diferenciados:

- **PLATFORM:** permisos de administración global de VernuDesk.
- **ORGANIZATION:** permisos dentro de una organización.

El catálogo puede compartir estructura física (`roles`, `permissions`, `role_permissions`) pero los registros se separan por `scope`. Las asignaciones globales se registran en `platform_user_roles`; los roles organizacionales se asignan en `organization_memberships`.

## Roles organizacionales del MVP

| Rol | Descripción |
|---|---|
| OWNER | Único propietario; puede transferir propiedad. |
| ADMIN | Administración operativa de la organización. |
| AGENT | Atiende tickets y utiliza herramientas de agente. |
| CUSTOMER | Acceso de cliente al portal y exclusivamente a sus propios tickets. |

Los códigos son predefinidos en el MVP. No se permite personalizar roles ni permisos por organización inicialmente.

## Roles de plataforma

Los roles de plataforma son independientes de los roles organizacionales. Los nombres y permisos concretos deben definirse en una matriz de producto/operación antes de habilitar funciones de operador. No asumir que OWNER de una organización tiene privilegios de plataforma.

## Tablas

- `authorization.roles`: `scope`, `code`, `name`, `is_system`.
- `authorization.permissions`: `scope`, `code`, `description`.
- `authorization.role_permissions`: relación N:M.
- `authorization.platform_user_roles`: asignaciones globales.
- `organizations.organization_memberships.role_id`: rol organizacional del miembro.

## Convención de permisos

Formato recomendado: `resource:action`, por ejemplo:
- `tickets:read`
- `tickets:create`
- `tickets:assign`
- `tickets:resolve`
- `tickets:close`
- `knowledge:publish`
- `members:invite`
- `audit:read`
- `organization:settings:update`

Los códigos son ilustrativos y deben cerrarse en una matriz versionada.

## Reglas de seguridad

1. Validar que el rol y permiso pertenezcan al mismo scope.
2. Validar membresía activa y estado de organización.
3. El rol OWNER debe ser único por organización.
4. Las transferencias de propiedad deben ser transaccionales y auditadas.
5. La pertenencia a una empresa externa no concede visibilidad de tickets de compañeros.
6. Las reglas de visibilidad de documentos y tickets se evalúan además del permiso general.
7. RLS filtra filas; RBAC decide acciones. Ambos son necesarios.
