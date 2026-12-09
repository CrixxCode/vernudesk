# Plan de implementación de base de datos

## Objetivo

Construir progresivamente el modelo aprobado, sin convertir el catálogo completo de extensibilidad en requisito de la primera entrega.

## Hito 0 — Database Foundation

- Fijar versión de PostgreSQL y pgvector.
- Crear base, roles, esquemas y extensiones.
- Configurar Flyway.
- Definir UUID v7 y convención de timestamps.
- Configurar rol runtime sin BYPASSRLS.
- Implementar contexto tenant por transacción.
- Aplicar RLS en tablas iniciales.
- Preparar Testcontainers y pipeline de migraciones.

**Criterio de salida:** base vacía migrable; prueba de RLS que demuestra aislamiento entre dos tenants.

## Hito 1 — Identity, Authorization y Organizations

- Usuarios globales y perfil.
- Email/contraseña y sesiones.
- Catálogo RBAC por scope.
- Organizaciones, slug, estados y settings.
- Invitaciones, propiedad única y transferencia.
- Membresías y equipos.
- Clientes individuales y empresas externas.
- Feature flags.

**Criterio de salida:** operador crea organización e invita propietario; miembros acceden solo con membresía válida.

## Hito 2 — Ticket Management

- Catálogos de estado y tipo.
- Tickets UUID y código configurable.
- Prioridad, categorías, subcategorías y tags.
- Asignación a equipo/agente.
- Comentarios públicos/internos.
- Historial y relaciones/duplicados.
- Reglas de reapertura.
- Visibilidad individual de tickets de clientes.

**Criterio de salida:** flujos completos de creación, asignación, resolución, reapertura y cierre probados.

## Hito 3 — Knowledge Base

- Colecciones, categorías, tags y documentos.
- Artículos estructurados y PDF.
- Versiones y traducciones.
- Visibilidad por cliente/interno/equipo.
- Storage privado.
- Jobs asíncronos y reintentos.
- Chunks, embeddings y búsqueda híbrida.
- Feedback y relación con tickets.

**Criterio de salida:** artículo/PDF procesado, consultable y filtrado por permisos/tenant.

## Hito 4 — AI Assistant

- Proveedor/modelo inicial.
- Tipos cliente/agente.
- Conversaciones y mensajes persistentes.
- Prompt templates/versiones y configuración organizacional.
- RAG, citas y feedback.
- Usage, límites y métricas.
- Ejecuciones, etapas y errores.
- Aprobación humana para aplicar cambios.

**Criterio de salida:** asistente responde con citas trazables y no ejecuta cambios de negocio sin aprobación.

## Hito 5 — Communications

- Portal web y bandejas de correo.
- Enrutamiento a equipos.
- Inbound email y validación de remitentes no registrados.
- Outbox, idempotencia y reintentos.
- Plantillas/versiones y preferencias.
- Entregas, intentos y webhooks de proveedor.
- Centro interno y digests.

**Criterio de salida:** notificación persistente, reintentable y rastreable de extremo a extremo.

## Hito 6 — Governance y hardening

- Auditoría transversal y permisos de lectura.
- Retención, privacidad y eliminación programada.
- Exportaciones asíncronas.
- Backups/PITR y restauraciones probadas.
- Revisión de índices y consultas.
- Pruebas de concurrencia y aislamiento.
- Revisión de seguridad y observabilidad.

**Criterio de salida:** procedimientos de auditoría, exportación, eliminación y recuperación verificados.

## Pruebas transversales obligatorias

- Migración desde cero y upgrade desde versión previa.
- RLS con rol de runtime.
- Integridad de claves compuestas.
- Concurrencia en código de ticket y transferencia de propiedad.
- Bloqueo optimista de entidades editables.
- Outbox idempotente y recuperación de jobs.
- Visibilidad de tickets/documentos.
- Restauración y reconciliación de archivos.
