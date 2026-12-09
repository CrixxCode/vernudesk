# ADR-0003 — Roles de base de datos, contexto de organización y RLS

- **Fecha:** 2026-12-09
- **Estado:** Aceptado (implementado en `VD-S1-01`)
- **Decisiones relacionadas:** VD-025, VD-026 y VD-027 en [`VERNUDESK_DECISIONES_TECNICAS.md`](../VERNUDESK_DECISIONES_TECNICAS.md); referencia de diseño en [`database/MULTI_TENANCY.md`](../database/MULTI_TENANCY.md) y `database/adr/ADR-001` a `ADR-003`
- **Resuelve provisionalmente:** P-15 (generación de UUID v7)

## Contexto

VD-025 exige Row-Level Security en las tablas empresariales. Hasta el Sprint 0, el backend y Flyway se conectaban con el usuario creado por la imagen de PostgreSQL, que es superusuario y se salta RLS. PostgreSQL 17, la versión del entorno, no incluye la función `uuidv7()` que pide VD-027.

## Decisión

1. **Tres roles:**
   - superusuario de arranque (`DB_ADMIN_USER`): solo inicializa el volumen local;
   - dueño (`DB_OWNER_USER`, por defecto `vernudesk_owner`): es propietario de la base de datos y de todos los objetos; Flyway migra con él;
   - aplicación (`DB_APP_USER`, por defecto `vernudesk_app`): rol del backend, sin `SUPERUSER` ni `BYPASSRLS` y sin permiso para crear objetos.

   El script [`docker/postgres/initdb/10-create-roles.sh`](../../docker/postgres/initdb/10-create-roles.sh) los crea en local y en las pruebas (Testcontainers usa el mismo script).
2. **Permisos:** cada migración que crea un esquema concede `USAGE` y permisos por defecto `SELECT, INSERT, UPDATE, DELETE` sobre sus tablas al rol de aplicación, que se recibe mediante el *placeholder* de Flyway `${app-role}`. No se concede `TRUNCATE` porque RLS no lo filtra.
3. **Contexto de organización por transacción:** `set_config('app.current_organization_id', <id>, true)`, leído por `public.current_organization_id()`. En Java lo fija `organizations.internal.OrganizationDatabaseContext`, que exige una transacción activa y solo puede usarse dentro del módulo `organizations`, dueño de la validación de membresías.
4. **Patrón de tabla empresarial:** `ENABLE` y `FORCE ROW LEVEL SECURITY` con una política `USING` y `WITH CHECK` de la forma `organization_id = public.current_organization_id()`.
5. **UUID v7 provisional:** función SQL `public.uuid_generate_v7()` (RFC 9562, sin extensiones) como valor por defecto de las claves primarias. Funciona también en los *seeds* SQL. Al actualizar a una versión de PostgreSQL con `uuidv7()` nativa, se sustituirá mediante una migración nueva.

## Alternativas consideradas

- **Seguir con el superusuario y añadir RLS:** descartada; las políticas no se aplicarían.
- **Usar el superusuario para las migraciones:** descartada; los objetos quedarían a nombre de un rol con privilegios totales, en contra de `database/MULTI_TENANCY.md`.
- **Crear los roles en una migración Flyway:** descartada; obligaría a dar `CREATEROLE` al dueño y a poner contraseñas en migraciones versionadas.
- **Actualizar ya a PostgreSQL 18 por `uuidv7()`:** pospuesta; implica cambio de versión mayor y de la ruta del volumen de datos, y la versión del entorno de despliegue sigue pendiente.
- **Generar UUID v7 solo en Java:** pospuesta; los *seeds* SQL de VD-S1-03 también necesitan identificadores. Si se incorpora JPA, la generación en la aplicación debe producir igualmente UUID v7.

## Consecuencias

- **Positivas:** RLS es efectivo para el backend; el contexto no sobrevive a la transacción ni pasa a otra conexión del pool; las pruebas usan los mismos roles que el entorno local.
- **Negativas y riesgos:** el `.env` local necesita tres contraseñas y el volumen creado antes de este cambio debe recrearse, porque el script de roles solo se ejecuta al inicializar el volumen. RLS no protege frente a un backend comprometido: el rol de aplicación puede fijar cualquier contexto, por lo que la validación de membresía (VD-S1-07) sigue siendo obligatoria. Las extensiones que requieran superusuario (por ejemplo, pgvector) deberán instalarse desde el rol de arranque.

## Validación

- `PostgreSqlIntegrationTests`: migraciones aplicadas por el dueño; rol de aplicación sin `SUPERUSER`/`BYPASSRLS` y sin permiso para crear objetos; esquemas del dueño; UUID v7 con versión, variante y orden temporal correctos.
- `OrganizationDatabaseContextIntegrationTests`: aislamiento entre dos organizaciones, ausencia de filas sin contexto, rechazo de escrituras en otra organización, contexto que no sobrevive a su transacción, exigencia de transacción y `FORCE` aplicado también al dueño.
- Arranque con Compose y perfil `local` sobre un volumen nuevo: salud `UP`, Flyway V1 y V2 aplicadas por `vernudesk_owner`, backend conectado como `vernudesk_app`.
