# VernuDesk — Database Design v1.0

Documentación consolidada del diseño de datos de VernuDesk. Este paquete está pensado para ubicarse en `docs/database/` del repositorio.

## Estado

- **Fases de definición:** 8 de 8 completadas.
- **Decisiones aprobadas:** 88.
- **Catálogo preliminar:** 99 tablas candidatas en 10 esquemas PostgreSQL.
- **Estado de implementación:** diseño documentado; DDL, migraciones y pruebas aún pendientes.

> El inventario de tablas es una propuesta de diseño, no una afirmación de que las 99 tablas deban crearse en el MVP. Los nombres, columnas, restricciones e índices deben validarse durante el modelado lógico detallado y la implementación.

## Lectura recomendada

1. `DATABASE_DESIGN.md` — visión global y principios.
2. `DATABASE_DECISIONS.md` — decisiones aprobadas de las ocho fases.
3. `DATA_DICTIONARY.md` — catálogo de tablas y columnas principales.
4. `ERD.md` — relaciones conceptuales.
5. `MULTI_TENANCY.md` y `RBAC.md` — seguridad y autorización.
6. `MIGRATION_STRATEGY.md`, `INDEXING_STRATEGY.md` y `BACKUP_RECOVERY.md` — operación técnica.
7. `modules/` — especificación por dominio.
8. `adr/` — decisiones arquitectónicas registradas.

## Estructura

```text
docs/database/
├── README.md
├── DATABASE_DESIGN.md
├── DATABASE_DECISIONS.md
├── DATA_DICTIONARY.md
├── ERD.md
├── MULTI_TENANCY.md
├── RBAC.md
├── INDEXING_STRATEGY.md
├── MIGRATION_STRATEGY.md
├── DATA_RETENTION.md
├── BACKUP_RECOVERY.md
├── IMPLEMENTATION_PLAN.md
├── modules/
└── adr/
```

## Convenciones

- PostgreSQL como fuente de verdad relacional.
- UUID v7 para entidades principales; claves compuestas para relaciones tenant-scoped cuando aporten integridad.
- `TIMESTAMPTZ` para instantes.
- `JSONB` solo para metadatos, configuraciones y contenido estructurado que realmente lo requiera.
- `organization_id` en tablas propiedad de un tenant.
- RLS en tablas empresariales, además de autorización en Spring Security.
- Flyway para migraciones SQL incrementales.
- Los secretos se guardan en un gestor de secretos; la base de datos conserva referencias, no credenciales en claro.
