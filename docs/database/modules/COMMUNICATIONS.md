# Módulo Communications

## Responsabilidad
Canales, bandejas de soporte, email entrante, plantillas, preferencias, entregas, reintentos, notificaciones internas, digests y Outbox.

## Tablas
`communication_channels`, `support_inboxes`, `support_inbox_team_routes`, `email_provider_accounts`, `inbound_email_messages`, `unverified_sender_requests`, `notification_templates`, `notification_template_versions`, `notification_preferences`, `notification_events`, `notification_deliveries`, `notification_delivery_attempts`, `notification_provider_events`, `in_app_notifications`, `notification_groups`, `notification_digests`, `outbox_events`, `communication_threads`.

## Reglas
- Canales iniciales: portal web, email y notificación interna.
- Múltiples bandejas por organización con rutas a equipos.
- Email entrante crea ticket inicialmente.
- Remitente no registrado: solicitud pendiente de validación; no crear usuario automáticamente.
- Preparar `communication_threads` para bidireccionalidad futura.
- Plantillas versionadas y multilingües, con personalización por tenant.
- Preferencias por organización, usuario, evento y canal.
- Avisos críticos obligatorios no pueden deshabilitarse por preferencias ordinarias.
- Outbox en la misma transacción que el cambio de negocio.
- Consumidores idempotentes; reintentos con backoff y dead-letter/estado de fallo.
- Registrar intentos, errores, entrega y eventos webhook del proveedor.
- Centro in-app persistente con read/archive/grouping.
- Inmediatas y resúmenes periódicos.
