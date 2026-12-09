# Módulo Governance

## Responsabilidad
Retención, solicitudes de privacidad, eliminación programada de organizaciones, purgas y exportaciones.

## Tablas
`retention_policies`, `organization_retention_overrides`, `privacy_requests`, `privacy_request_events`, `organization_deletion_requests`, `data_purge_jobs`, `data_export_jobs`, `data_export_artifacts`.

## Reglas
- Políticas globales por tipo de dato.
- Overrides de organización dentro de límites permitidos.
- Solicitudes: ACCESS, EXPORT, RECTIFICATION, ERASURE.
- Estados y eventos de seguimiento.
- Eliminación de organización con período de recuperación y exportación previa opcional.
- Purga coordinada de DB, object storage, embeddings y sistemas externos.
- Exportaciones asíncronas, privadas, con checksum y expiración.
- Enlaces temporales; no hacer públicos los objetos.
- Tras restauración PITR, reconciliar solicitudes de purga ya completadas.
