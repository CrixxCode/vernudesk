# Registro de decisiones — 8 fases

Este documento resume las 88 decisiones funcionales y técnicas confirmadas por el propietario del producto.

## Fase 1 — Identidad y acceso (8)

1. RBAC completo con tablas de roles, permisos y relaciones; sin personalización de roles en el MVP.
2. Jerarquía organizacional: Propietario, Administrador, Agente y Cliente.
3. Roles y permisos globales de plataforma independientes del ámbito de roles organizacionales.
4. Identidad extensible a múltiples proveedores; inicialmente correo y contraseña.
5. 2FA contemplado en el diseño, implementación posterior al MVP.
6. Perfil global con información adicional específica por organización.
7. El operador crea la organización e invita a su primer propietario o administrador.
8. Gestión de sesiones, dispositivos e historial de accesos.

## Fase 2 — Organizaciones (8)

1. Un único propietario por organización, transferible.
2. Equipos de soporte; un agente puede pertenecer a varios equipos.
3. Clientes individuales y clientes agrupados en empresas externas.
4. Slug en MVP; subdominios y dominios personalizados en el futuro.
5. Estados: pendiente, activa, suspendida, archivada y programada para eliminación.
6. Personalización: nombre, logotipo, colores, idioma y zona horaria.
7. Configuraciones independientes y feature flags por organización.
8. Membresía con rol, estado, cargo, nombre visible, teléfono laboral y zona horaria opcionales.

## Fase 3 — Tickets (10)

1. UUID interno y código legible con prefijo configurable, por ejemplo `ACME-1042`.
2. Catálogo de estados predefinidos; ampliable a estados personalizados después del MVP.
3. Prioridades: baja, media, alta y urgente.
4. Asignación a un equipo y opcionalmente a un agente de ese equipo.
5. Categorías, subcategorías y múltiples etiquetas.
6. Tipos: consulta, incidente, solicitud de servicio y problema.
7. Un cliente solo ve sus propios tickets, aunque pertenezca a una empresa externa.
8. Tickets resueltos reabribles; tickets cerrados no reabribles.
9. Historial de estados, asignaciones, prioridades, categorías y demás cambios relevantes.
10. Relaciones entre tickets y marcado de duplicados.

## Fase 4 — Base de conocimientos (12)

1. Arquitectura extensible a documentos y fuentes externas; inicialmente artículos y PDF.
2. Colecciones, categorías, subcategorías y etiquetas.
3. Visibilidad: compartido con clientes, interno y restringido a equipos.
4. Ciclo: borrador, publicado y archivado.
5. Historial completo de versiones.
6. Artículos con contenido enriquecido y almacenamiento estructurado.
7. Múltiples idiomas y relaciones entre traducciones.
8. Procesamiento RAG asíncrono con estados, reintentos y errores.
9. Fragmentos con versión, página/sección, metadatos y modelo de embeddings.
10. Búsqueda híbrida: texto completo y similitud vectorial.
11. Valoración útil/no útil.
12. Vincular documentos a tickets y convertir resoluciones en borradores de artículos.

## Fase 5 — Inteligencia artificial (13)

1. Conversaciones persistentes con título, historial, archivado y eliminación.
2. Asistentes de clientes y agentes; arquitectura extensible a asistentes especializados.
3. Capacidades de agentes: asistencia, sugerencias de categorías/prioridades y borradores de artículos.
4. Contexto: base de conocimientos, ticket seleccionado e historial de conversación actual.
5. Múltiples proveedores mediante arquitectura extensible, uno activo inicialmente.
6. Configuración por organización, incluyendo personalidad, tono e instrucciones.
7. Plantillas de prompts versionadas, por tipo de asistente y personalización controlada.
8. Trazabilidad de mensaje, modelo, prompt, fragmentos recuperados, puntuaciones y citas.
9. Consumo por organización/usuario: solicitudes, tokens, modelo, latencia y costo estimado.
10. Límites globales, organizacionales y por usuario con períodos configurables.
11. Feedback útil/no útil, motivo y comentario opcional.
12. IA sugiere y redacta; aprobación humana antes de aplicar cambios.
13. Logs de ejecuciones, etapas RAG, errores y métricas, minimizando datos sensibles.

## Fase 6 — Comunicaciones (12)

1. Arquitectura multicanal extensible; portal web y correo inicialmente.
2. Múltiples bandejas por organización con equipos y enrutamiento independiente.
3. Correo entrante crea tickets inicialmente; arquitectura preparada para bidireccionalidad.
4. Remitentes no registrados quedan pendientes de validación; no se crea cuenta automáticamente.
5. Canales extensibles; correo e interno inicialmente, preparados para push/SMS.
6. Preferencias por organización, usuario, evento y canal; avisos críticos obligatorios.
7. Plantillas versionadas, multilingües y personalizables por organización.
8. Envío asíncrono persistente con Transactional Outbox, reintentos e idempotencia.
9. Seguimiento de estados, intentos, errores, confirmaciones y eventos del proveedor.
10. Arquitectura para múltiples proveedores de correo, uno activo inicialmente.
11. Centro interno persistente con leído/no leído, archivado y agrupación.
12. Notificaciones inmediatas y resúmenes periódicos.

## Fase 7 — Auditoría y gobierno (13)

1. Auditoría transversal de operaciones relevantes con actor, organización, recurso y acción.
2. Cambios anteriores/posteriores, correlación y contexto técnico autorizado.
3. Auditoría central y eventos específicos de dominio, evitando duplicación innecesaria.
4. Registros append-only, sin modificación o eliminación ordinaria.
5. Permisos específicos y separación entre auditoría de plataforma y organizacional.
6. Archivado, eliminación lógica o eliminación física controlada según entidad.
7. Políticas globales por tipo de dato y ajustes organizacionales dentro de límites.
8. Eliminación programada de organización, recuperación, exportación opcional y purga controlada.
9. Solicitudes de acceso, exportación, rectificación y eliminación con seguimiento.
10. Auditoría de seguridad: permisos, invitaciones, transferencias y accesos denegados relevantes.
11. Logs estructurados, métricas y trazas externas correlacionadas.
12. Exportaciones asíncronas, inicialmente tickets y auditoría, archivos privados y enlaces temporales.
13. Backups automatizados, PITR y pruebas periódicas de restauración.

## Fase 8 — Diseño físico (12)

1. Un esquema PostgreSQL por módulo, compartido entre tenants.
2. UUID v7 para entidades principales y claves compuestas cuando corresponda.
3. Validaciones backend, claves compuestas y RLS desde el inicio en tablas empresariales.
4. Modelo relacional normalizado; JSONB para metadatos, configuraciones y contenido estructurado.
5. Object storage privado con registro común de metadatos y relaciones por módulo.
6. Flyway incremental, seeds versionados, pruebas y evolución compatible.
7. Índices según consultas principales y optimización basada en mediciones.
8. Bloqueo optimista y bloqueos transaccionales para operaciones críticas.
9. Testcontainers, migraciones, restricciones, concurrencia, aislamiento tenant y recuperación de trabajos.
10. Diseñar modelo completo y diferenciar MVP Core, ampliaciones y futuro.
11. Objetivo inicial RPO 1 hora y RTO 4 horas.
12. Documentación completa, diccionario, ERD global/modular, ADR, seguridad y migraciones.

## Recuento

| Fase | Decisiones |
|---|---:|
| 1. Identidad y acceso | 8 |
| 2. Organizaciones | 8 |
| 3. Tickets | 10 |
| 4. Conocimiento | 12 |
| 5. IA | 13 |
| 6. Comunicaciones | 12 |
| 7. Auditoría y gobierno | 13 |
| 8. Diseño físico | 12 |
| **Total** | **88** |
