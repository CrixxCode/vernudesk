# Retención, privacidad y eliminación

## Principios

- Política global por tipo de dato.
- Ajustes organizacionales dentro de límites globales y legales.
- Minimización de datos sensibles en logs, prompts, eventos y auditoría.
- El ciclo de vida depende de la entidad: archivado, eliminación lógica, anonimización o purga física.
- Las obligaciones legales/contractuales deben validarse por jurisdicción y tipo de cliente.

## Valores iniciales ilustrativos

Los períodos siguientes son hipótesis operativas para estimación, no requisitos legales ni valores aprobados por el usuario:

| Tipo | Propuesta inicial |
|---|---:|
| Eventos de auditoría | 365 días |
| Eventos de autenticación | 180 días |
| Ejecuciones técnicas de IA | 90 días |
| Entregas de correo | 90 días |
| Notificaciones | 180 días |
| Remitentes no validados | 30 días |
| Artefactos de exportación | 7 días |
| Período de recuperación de organización | 30 días |
| Backups operativos | 30 días |

La retención de backups es distinta de la retención de datos en producción. Un proceso de eliminación debe considerar que una restauración PITR puede recuperar datos previamente purgados; definir controles de re-purga tras restauración.

## Estrategias por entidad

- Usuarios: desactivación y anonimización cuidadosamente coordinada; un usuario global puede tener membresías en varios tenants.
- Membresías: revocación y conservación mínima de trazabilidad.
- Tickets y comentarios: archivado, retención y redacción según política.
- Documentos: archivado; purgar versiones, chunks y embeddings derivados cuando corresponda.
- Conversaciones IA: archivado/eliminación lógica y purga según política.
- Sesiones/tokens: revocación y eliminación por expiración.
- Archivos: borrar objeto y metadatos según política, con verificación.
- Auditoría: append-only para operación ordinaria; retención y purga privilegiada bajo proceso autorizado y auditado.

## Eliminación de organización

Estados de organización: PENDING, ACTIVE, SUSPENDED, ARCHIVED, PENDING_DELETION. El proceso debe:
1. Autorizar solicitud.
2. Verificar propiedad/permisos.
3. Programar fecha y período de recuperación.
4. Permitir exportación previa opcional.
5. Bloquear operaciones de negocio según política.
6. Purgar en orden dependencias: jobs, archivos, embeddings, comunicaciones y datos de negocio.
7. Registrar resultado mínimo permitido.
8. Verificar recursos externos.
9. Evitar reintroducción permanente de datos por restauraciones.

## Solicitudes de privacidad

Registrar solicitudes de acceso, exportación, rectificación y eliminación con estado, responsable, fechas y eventos. Las decisiones legales y excepciones deben ser revisadas por responsables humanos.
