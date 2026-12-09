# Módulo Authorization

## Responsabilidad
RBAC de plataforma y organización, con ámbitos independientes.

## Tablas
`roles`, `permissions`, `role_permissions`, `platform_user_roles`. Las membresías organizacionales referencian un rol de scope ORGANIZATION.

## Modelo
- `roles.scope`: `PLATFORM` u `ORGANIZATION`.
- `permissions.scope`: mismo concepto.
- `role_permissions`: relación N:M; impedir mezcla de scopes.
- `platform_user_roles`: asignación global.
- `organization_memberships.role_id`: asignación de rol organizacional.

## Roles de organización MVP
OWNER, ADMIN, AGENT, CUSTOMER. Predefinidos y no personalizables en MVP.

## Reglas
- Un solo OWNER activo por organización.
- Plataforma y organización tienen permisos distintos.
- La autorización requiere contexto de organización y membresía activa.
- RLS no sustituye RBAC.
- Los cambios de roles/permisos e invitaciones se auditan.
