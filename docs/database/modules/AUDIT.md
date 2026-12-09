# Módulo Audit

## Responsabilidad
Registro transversal de operaciones relevantes de plataforma y organización.

## Tabla
`audit_events`.

## Campos principales
Actor, organización, ámbito, acción, tipo/ID de recurso, valores anteriores/posteriores autorizados, correlation_id, contexto técnico permitido, resultado y fecha.

## Reglas
- Append-only para operación ordinaria.
- Sin actualización/eliminación desde el rol runtime.
- Acceso mediante permisos específicos.
- Separar lectura de auditoría de plataforma y de organización.
- Evitar secretos, tokens, contraseñas y payloads sensibles.
- Historiales específicos de dominio siguen siendo fuente de detalle funcional.
- Correlacionar con logs, métricas y trazas externas.
- Retención/purga excepcional debe ser privilegiada, aprobada y auditada.
