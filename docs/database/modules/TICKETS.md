# Módulo Tickets

## Responsabilidad
Ciclo de vida de solicitudes de soporte, clasificación, asignación, comentarios, historial y relaciones.

## Tablas
`tickets`, `ticket_statuses`, `ticket_types`, `ticket_categories`, `ticket_subcategories`, `ticket_tags`, `ticket_tag_assignments`, `ticket_comments`, `ticket_events`, `ticket_assignments`, `ticket_relations`, `ticket_attachments`.

## Reglas
- UUID interno y código visible con prefijo configurable por organización.
- Código único por tenant.
- Prioridad: LOW, MEDIUM, HIGH, URGENT.
- Tipos: CONSULTATION, INCIDENT, SERVICE_REQUEST, PROBLEM.
- Estados predefinidos en catálogo; customizables en una etapa futura.
- Asignar a un equipo; agente opcional y perteneciente al equipo.
- Categoría, subcategoría y múltiples tags.
- Comentarios con visibilidad PUBLIC o INTERNAL.
- Cliente ve solo tickets propios; empresa externa no agrega visibilidad grupal.
- RESOLVED puede reabrirse; CLOSED no.
- Registrar cambios relevantes en `ticket_events`; historial de asignación en `ticket_assignments`.
- Relaciones soportan RELATED y DUPLICATE_OF; validar dirección y evitar ciclos según regla de negocio.
