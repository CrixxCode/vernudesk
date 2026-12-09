# Estrategia de migraciones — Flyway

## Principios

- Migraciones SQL incrementales, versionadas e inmutables una vez desplegadas.
- Seeds versionados para catálogos estables (roles, permisos, estados y tipos).
- Pruebas automáticas sobre PostgreSQL real mediante Testcontainers.
- Evolución compatible con despliegues progresivos.
- No editar una migración ya aplicada en ambientes compartidos; crear una nueva migración correctiva.

## Organización sugerida

```text
backend/
└── src/main/resources/db/migration/
    ├── V001__create_extensions.sql
    ├── V002__create_schemas.sql
    ├── V003__identity_foundation.sql
    ├── V004__authorization_foundation.sql
    ├── V005__organizations_foundation.sql
    ├── V006__tenant_rls_policies.sql
    └── ...
```

Puede organizarse por carpetas/módulos si la configuración de Flyway define explícitamente todas las locations y un orden único de ejecución.

## Orden recomendado

1. Extensiones y roles/privilegios de base de datos.
2. Esquemas y convenciones comunes.
3. Identity y authorization.
4. Organizations y RLS.
5. Tickets.
6. Storage y knowledge.
7. Assistant.
8. Communications y Outbox.
9. Audit y governance.
10. Índices avanzados y optimización medida.

Las dependencias entre esquemas determinan el orden final.

## Expand–migrate–contract

Para cambios incompatibles:
1. Expandir: añadir columna/tabla nullable o compatible.
2. Desplegar código que pueda leer/escribir ambas formas.
3. Migrar/backfill datos de forma controlada.
4. Cambiar lecturas al nuevo modelo.
5. Verificar.
6. Contract: retirar columnas/constraints antiguos en una versión posterior.

## Seeds

Los seeds deben ser idempotentes o ejecutarse mediante migraciones controladas. Mantener códigos estables para roles, permisos, estados y tipos. No sobrescribir personalizaciones legítimas en cada arranque.

## Reglas

- No usar `ddl-auto=update` en producción.
- Hibernate puede validar el esquema, no administrarlo.
- Migraciones destructivas requieren revisión, backup y plan de rollback/roll-forward.
- Probar migración desde base vacía y actualización desde la versión anterior.
- Documentar lock/timeout y ventanas de ejecución para cambios grandes.
