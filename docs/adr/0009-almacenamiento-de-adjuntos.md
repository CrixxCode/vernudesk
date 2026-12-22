# ADR-0009: Almacenamiento de adjuntos de tickets

- **Fecha:** 2026-12-21
- **Estado:** Aceptado (el responsable aprobó el 2026-12-21 la opción A, los límites y los tipos propuestos, y los adjuntos del ticket sin comentario; VD-043). Resuelve P-4 y, para el módulo `storage`, P-14. Se implementa en `VD-S2-05`.
- **Decisiones relacionadas:** VD-012 (entidad `TicketAttachment`, descargas autorizadas), VD-015 (recomendación de almacenamiento privado compatible con S3), VD-024 (módulo `storage`), VD-041 y VD-042 (tickets cerrados), [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md) (permisos `ticket_attachments:*`, regla 2: un cliente nunca ve adjuntos de notas internas), [`database/modules/STORAGE.md`](../database/modules/STORAGE.md) (binarios fuera de PostgreSQL, objetos privados).

## Contexto

`VD-S2-05` pide subir y descargar adjuntos de tickets con límites, almacenamiento privado y autorización en cada descarga. Hay que decidir:

1. **Dónde se guardan los binarios.** VD-015 recomienda un almacenamiento compatible con S3, pero el proveedor sigue pendiente (P-4), igual que el *hosting* de la demo (P-9). El diseño de datos v1.0 saca los binarios de PostgreSQL.
2. **Qué módulo los gestiona.** VD-024 prevé un módulo `storage`, aún sin crear, y sus dependencias están pendientes (P-14). Los PDF de la base de conocimientos (Sprint 3) necesitarán lo mismo.
3. **Qué límites y protecciones aplicamos.** Los archivos subidos son entrada no confiable (AGENTS.md §8): tipo, tamaño, nombre y contenido.

Dato externo relevante: la edición comunitaria de MinIO, el emulador de S3 más habitual en local, dejó de publicar imágenes Docker en octubre de 2025 y quedó en modo de mantenimiento en diciembre de 2025. Montar hoy un S3 local exige elegir y mantener otra imagen (Garage, SeaweedFS, LocalStack o una réplica de MinIO).

## Opciones

| Opción | Resumen | A favor | En contra |
|---|---|---|---|
| **A. Sistema de archivos local tras una interfaz** | El módulo `storage` expone `ObjectStorage` (guardar, leer y borrar por clave) con una única implementación en disco. El adaptador S3 se escribe cuando se decida el *hosting* (P-9). | Sin servicios ni dependencias nuevas; pruebas simples con un directorio temporal; no adelanta P-9. | El despliegue necesita disco persistente o el adaptador S3; no hay URL firmadas; la interfaz tiene un solo uso hasta entonces. |
| B. Compatible con S3 desde ya | SDK de S3 en el backend, un emulador en `compose.yaml` y Testcontainers, y un proveedor real al desplegar. | Igual en local y en producción; sigue VD-015 al pie de la letra; permite URL firmadas. | Una dependencia y un contenedor más; hay que elegir emulador tras el cambio de MinIO; decide de facto parte de P-9. |
| C. `bytea` en PostgreSQL | El binario va en una columna de la tabla de adjuntos. | Transaccional; RLS protege también el binario; una sola copia de seguridad. | Contradice `STORAGE.md`; hace crecer la base de datos y la memoria por petición; habría que migrar después. |

## Decisión

**Opción A**, con estas reglas:

### 1. Módulo `storage` mínimo

- Se crea el paquete `com.vernudesk.storage` con la interfaz pública `ObjectStorage` y la implementación `internal.FileSystemObjectStorage`. **No tiene tablas ni esquema**: solo guarda y lee bytes por clave.
- **Dependencias (P-14 para `storage`):** `storage` no depende de ningún módulo; `tickets` añade `storage` a sus `allowedDependencies`. `ApplicationModulesTests` pasa a esperar siete módulos.
- La clave la genera siempre el backend: `{organizationId}/{uuid v7}`. Nunca se deriva del nombre del archivo ni de datos del cliente. La implementación resuelve la ruta bajo el directorio raíz y rechaza cualquier clave que salga de él (*path traversal*).
- El directorio raíz se configura con `VERNUDESK_STORAGE_ROOT`. En local vale `./data/storage`, que queda ignorado por Git, y en las pruebas se usa un directorio temporal.

### 2. Metadatos en `tickets.ticket_attachments`

- Una sola tabla nueva, en el esquema del módulo dueño: `organization_id`, `ticket_id`, `comment_id` (nulo si el adjunto es del ticket), `uploader_membership_id`, `storage_key`, `original_filename`, `content_type`, `size_bytes`, `sha256` y `created_at`.
- Lleva claves compuestas `(organization_id, …)` hacia el ticket, el comentario y la membresía, `UNIQUE (organization_id, id)`, RLS con `ENABLE` y `FORCE`, y UUID v7. Se aplica igual que en las demás tablas.
- No se crea la tabla `storage.stored_objects` del diseño v1.0 hasta que la base de conocimientos demuestre que hace falta un registro común (sería el segundo caso real).

### 3. Visibilidad y autorización

- **Visibilidad heredada:** un adjunto sin comentario es público, porque forma parte del ticket; un adjunto de un comentario tiene la visibilidad de ese comentario.
- **Subir** exige `ticket_attachments:upload`, poder leer el ticket (ADR-0006 §4, regla 1) y, si va en un comentario, ser su autor. Un ticket cerrado solo admite adjuntos en notas internas, por coherencia con VD-042.
- **Descargar** exige `ticket_attachments:download` y poder leer el ticket. Un adjunto de una nota interna exige además `ticket_comments:internal`. Si falla cualquiera de las dos condiciones, se responde `404`, igual que con los tickets.
- **La descarga siempre pasa por el backend** (`GET …/attachments/{id}/content`), que comprueba el permiso en cada petición. No existen rutas directas ni URL públicas del almacenamiento.

### 4. Límites y protecciones

- **Tamaño máximo:** 10 MB por archivo y hasta 5 archivos por petición. Se aplican tanto en la configuración *multipart* de Spring como en el servicio.
- **Tipos permitidos (lista cerrada):** PDF, PNG, JPEG, WebP y texto plano UTF-8.
  - El tipo se comprueba por la **firma del contenido** (los primeros bytes), no por la extensión ni por el `Content-Type` que envía el navegador.
  - El texto plano debe ser UTF-8 válido y no contener bytes nulos.
  - Quedan fuera SVG y HTML, que podrían ejecutar código en el navegador, y los formatos de Office, cuyo contenido es más difícil de validar.
- **Nombre original:** se guarda saneado (sin rutas ni caracteres de control, hasta 255 caracteres), solo para mostrarlo.
- **Respuesta de descarga:**
  - `Content-Type` con el tipo validado;
  - `Content-Disposition: attachment` con el nombre codificado (RFC 6266);
  - `X-Content-Type-Options: nosniff`;
  - `Cache-Control: private, no-store`.
  - El navegador nunca muestra el archivo dentro de la aplicación.
- Se calcula la suma SHA-256 al subir y se guarda para comprobar la integridad.

### 5. Coherencia entre archivo y fila

- Primero se escribe el archivo y después se inserta la fila en la transacción. Si la transacción se deshace, un *callback* de `afterCompletion` borra el archivo.
- Si el proceso se cae entre los dos pasos, puede quedar un archivo huérfano sin fila. Ese riesgo se acepta: no da acceso a nada y una tarea de reconciliación puede limpiarlo más adelante.
- **No se borran adjuntos en el MVP:** `VD-S2-05` solo pide subir y descargar.
- **Actualización (22-12-2026, VD-045):** `ObjectStorage` gana `delete(key)` para la base de conocimientos (`VD-S3-02`), como ya preveía la opción A. Dentro de una transacción, el archivo se borra en `afterCompletion` solo si la transacción se confirma; si se deshace, se conserva, porque su fila sigue apuntando a él. Si el borrado falla tras confirmar, queda un huérfano, con el mismo riesgo aceptado arriba. Los adjuntos de tickets siguen sin borrarse.

## Alternativas consideradas

| Alternativa | Por qué no se propone |
|---|---|
| B. S3 desde ya | Es la dirección de llegada (VD-015) y la interfaz de la opción A la deja preparada. Hoy añadiría un emulador sin imagen oficial mantenida y adelantaría P-9 sin necesidad. |
| C. `bytea` en PostgreSQL | Es la más simple y aprovecha RLS, pero contradice el diseño de datos y obligaría a migrar los binarios después. |
| Adjuntos dentro de `tickets`, sin módulo `storage` | La base de conocimientos (Sprint 3) necesitará el mismo almacenamiento. VD-024 ya prevé el módulo y es casi gratis crearlo ahora, sin tablas. |
| Tabla común `storage.stored_objects` ya | Es una tabla y una dependencia más sin un segundo caso real. Se reconsiderará en el Sprint 3. |
| Detección de tipo con Apache Tika | Es una dependencia grande para cinco tipos cuyas firmas se comprueban en pocas líneas. |
| Antivirus (por ejemplo ClamAV) | Añade un servicio más. Se compensa con la lista cerrada de tipos y la descarga siempre como adjunto; se revisará en el Sprint 6 (endurecimiento). |

## Consecuencias

**Positivas:** P-4 se resuelve sin elegir proveedor ni adelantar P-9. Los binarios quedan fuera de PostgreSQL, como pide el diseño de datos. Cada descarga se autoriza en el backend con las mismas reglas que los tickets y los comentarios. La base de conocimientos podrá reutilizar `ObjectStorage`.

**Negativas / riesgos aceptados:**
- **RLS no protege el binario**, solo la fila de metadatos. La protección del archivo depende de que nadie más acceda al directorio y de que la descarga pase siempre por el backend.
- El despliegue (P-9) necesitará disco persistente con copia de seguridad, o el adaptador S3. Las copias de PostgreSQL y de los archivos son distintas y pueden desincronizarse.
- Sin antivirus ni cifrado propio: el cifrado en reposo depende del disco del entorno.
- Pueden quedar archivos huérfanos si el proceso se cae.
- Sin borrado de adjuntos ni cuotas por organización.

## Validación prevista

- `TicketAttachment`: migración `V7` desde una base de datos vacía; claves compuestas que rechazan ticket, comentario o membresía de otra organización; RLS con el rol de aplicación (otra organización, sin contexto).
- Subida: tamaño máximo y número de archivos; tipo falso, por ejemplo un HTML renombrado a `.pdf`, rechazado; SVG rechazado; nombre con `../` saneado; suma SHA-256 guardada.
- Descarga: cabeceras exactas; un cliente no descarga el adjunto de una nota interna ni el de otro cliente (mismo `404` que uno inexistente); otra organización `404`; sin `ticket_attachments:download` `403`.
- Ticket cerrado: adjunto público rechazado (`409`) y en nota interna aceptado.
- `FileSystemObjectStorage`: claves fuera del directorio raíz rechazadas; el archivo se borra si la transacción se deshace.
- `ApplicationModulesTests` con siete módulos y `storage` sin dependencias.

## Respuestas del responsable (2026-12-21)

1. Opción A: sistema de archivos tras `ObjectStorage`; el adaptador S3 llegará con el *hosting* (P-9).
2. Límites: 10 MB por archivo y hasta 5 archivos por petición.
3. Tipos: PDF, PNG, JPEG, WebP y texto plano UTF-8; no hace falta ninguno más.
4. Se permiten adjuntos del ticket sin comentario, que son públicos (por ejemplo, una captura al abrir la solicitud).
