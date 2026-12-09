# Multi-tenancy y Row-Level Security

## Decisión

Una sola base PostgreSQL, esquemas por módulo y datos de varias organizaciones compartidos en las mismas tablas. Las tablas de negocio propiedad de una organización deben incluir `organization_id`.

## Capas de aislamiento

1. Autenticación global del usuario.
2. Verificación de membresía activa en la organización solicitada.
3. Autorización RBAC por ámbito.
4. Reglas de negocio y visibilidad del recurso.
5. RLS en PostgreSQL.
6. Claves foráneas y restricciones compuestas.

RLS es defensa en profundidad; no sustituye los controles de aplicación.

## Contexto de tenant por transacción

La aplicación debe establecer el tenant en cada transacción de negocio antes de consultar tablas protegidas. Patrón conceptual:

```sql
SELECT set_config('app.current_organization_id', :organization_id, true);
```

El tercer argumento `true` limita el valor a la transacción. No utilizar `SET` de sesión persistente con conexiones reutilizadas en un pool.

## Ejemplo conceptual de política

```sql
ALTER TABLE tickets.tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE tickets.tickets FORCE ROW LEVEL SECURITY;

CREATE POLICY tickets_tenant_isolation
ON tickets.tickets
USING (
  organization_id =
  NULLIF(current_setting('app.current_organization_id', true), '')::uuid
)
WITH CHECK (
  organization_id =
  NULLIF(current_setting('app.current_organization_id', true), '')::uuid
);
```

La política real debe probarse con el rol de ejecución de la aplicación y el esquema final. Si el contexto no existe, la consulta debe fallar cerrada/no devolver filas.

## Roles PostgreSQL

- `vernudesk_owner`: propietario de objetos/migraciones, no utilizado por la aplicación.
- `vernudesk_app`: rol de runtime sin superuser ni `BYPASSRLS`.
- Roles de workers con permisos mínimos.
- Acceso operativo de emergencia separado, auditado y limitado.

Aplicar `FORCE ROW LEVEL SECURITY` en tablas sensibles cuando corresponda. Recordar que superusuarios y roles con `BYPASSRLS` pueden omitir RLS.

## Claves compuestas

Para impedir referencias cruzadas:
- crear `UNIQUE (organization_id, id)` en entidades padre tenant-scoped;
- usar FK `(organization_id, parent_id)` hacia `(organization_id, id)`;
- usar claves compuestas en tablas de asociación donde tenga sentido.

Ejemplo conceptual:

```sql
ALTER TABLE organizations.support_teams
  ADD CONSTRAINT uq_support_teams_org_id
  UNIQUE (organization_id, id);

ALTER TABLE tickets.tickets
  ADD CONSTRAINT fk_ticket_team_same_org
  FOREIGN KEY (organization_id, assigned_team_id)
  REFERENCES organizations.support_teams (organization_id, id);
```

## Excepciones

No todas las tablas llevan `organization_id`: usuarios globales, catálogos globales, roles/permisos globales y configuración de proveedores pueden ser globales. Las tablas mixtas deben definir explícitamente el ámbito.

## Workers y tareas del sistema

Los workers deben procesar un tenant por transacción, establecer contexto RLS y utilizar roles de mínimo privilegio. No crear un worker general con `BYPASSRLS` como solución de conveniencia. Las operaciones de plataforma multi-tenant deben ser explícitas, auditadas y diseñadas como tales.

## Pruebas obligatorias

- Tenant A no puede leer, insertar, modificar ni borrar filas de Tenant B.
- Contexto ausente no permite acceso accidental.
- El contexto de una transacción no se filtra a la siguiente conexión reutilizada.
- FKs compuestas rechazan relaciones entre tenants.
- Workers respetan RLS.
- RLS se prueba como rol runtime, no como superusuario ni propietario privilegiado.
