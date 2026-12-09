# Módulo Organizations

## Responsabilidad
Tenants, configuración, membresías, invitaciones, propiedad, equipos de soporte, clientes y empresas externas.

## Tablas
`organizations`, `organization_settings`, `organization_feature_flags`, `organization_memberships`, `organization_invitations`, `organization_ownership_transfers`, `support_teams`, `support_team_memberships`, `external_companies`, `customers`, `customer_company_memberships`, `organization_sequences`, `organization_domains` (futuro).

## Reglas
- Un único propietario por organización; transferencia transaccional y auditable.
- Estados: PENDING, ACTIVE, SUSPENDED, ARCHIVED, PENDING_DELETION.
- Slug en MVP; dominios personalizados en el futuro.
- Idioma y zona horaria configurables.
- Feature flags por organización.
- Agentes pueden pertenecer a varios equipos.
- Clientes individuales pueden pertenecer a empresas externas.
- La relación con una empresa no da acceso a tickets de otros clientes.
- La primera cuenta OWNER/ADMIN se crea por invitación del operador.
- `organization_sequences` debe bloquearse transaccionalmente para generar códigos de ticket sin duplicados.
