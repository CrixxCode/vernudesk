# Pantallas de tickets: disposición aprobada

- **Fecha:** 2026-12-21
- **Historia:** VD-S2-06 · **Marco:** alternativa D del Application Shell ([`../shell/direction-approved.md`](../shell/direction-approved.md), VD-031)
- **Prototipo de referencia:** [`dir-1-page.html`](dir-1-page.html). Capturas: `screenshots/l1-list.png`, `l1-agent.png`, `l1-customer-dark.png`, `new-form.png`, `m1.png`.

## Qué se mostró

Tres disposiciones clicables con los mismos datos de ejemplo y las mismas reglas del backend ([`index.html`](index.html)): **1 Page** (tabla y una página por ticket), **2 Split** (lista y ticket a la vez) y **3 Drawer** (el ticket como segundo canvas).

## Elección del responsable

Recomendación presentada: la disposición 1, con el formulario de creación también en una página propia. Motivos:
- Deja sitio para el asistente del Sprint 4 junto al ticket.
- Da una URL por ticket, que servirá para los enlaces de las notificaciones.
- Funciona igual para clientes y en el móvil.
- Es la más sencilla en Angular.

Respuesta del responsable (literal):

> «sí, haz commit y empieza con la disposición Page»

## Descripción de la disposición Page

**Rutas** (dentro del shell, `/o/:organizationId`):
- `tickets`: la bandeja. Se llama «Inbox» para el personal y «My requests» para el cliente.
- `tickets/new`: el formulario de creación, «New ticket» o «New request».
- `tickets/:ticketId`: el ticket.

El botón principal de la barra superior lleva a `tickets/new`.

**Bandeja**
- Usa la tabla del formato Console. Para el personal tiene las columnas ID, asunto, solicitante, estado, prioridad, asignado y actualización. Para el cliente, ID, asunto, estado y actualización.
- Cada fila se abre entera con un clic. El asunto es el enlace, para el teclado y los lectores de pantalla.
- Filtros (VD-S2-07, dirección A de [`filters/`](filters/index.html), elegida el 22-12-2026): búsqueda por asunto y desplegables «Status» (Open por defecto para el personal, All para el cliente) y «Assignee» (solo personal: Anyone, Assigned to me, Unassigned). Páginas de 25 con «1–25 of N» y anterior/siguiente. Sustituyen a los filtros segmentados del prototipo de la bandeja.
- Tiene estados de carga (esqueleto), vacío (con mensaje propio por rol y filtro) y error (con «Try again»).

**Ticket**
- Arriba tiene un enlace «volver» a la bandeja. La barra superior muestra la ruta `Inbox / #id`.
- La cabecera muestra el número, el estado, la prioridad, el asunto y la línea «Opened by …».
- Debajo, a la izquierda, va la conversación: la descripción como primer mensaje, con los archivos del ticket, y luego los comentarios. A la derecha va una columna de propiedades de 272 px.
- Por debajo de 1080 px, las propiedades pasan a un recuadro entre la cabecera y la conversación.
- Propiedades del personal:
  - **Estado** con solo los pasos permitidos (VD-041): «Start work», «Resolve», «Reopen» y «Close ticket». Cerrar pide confirmación en línea y se puede cancelar con `Esc`.
  - **Assignee**: un selector con el personal activo y el atajo «Assign to me».
  - **Priority**: un selector.
  - Datos de solicitante, creación y actualización.
  - En un ticket cerrado, los controles quedan desactivados y se explica por qué.
- El cliente solo ve el estado, quién lo atiende («Handled by») y las fechas.

**Conversación y compositor**
- Las notas internas llevan candado, la etiqueta «Internal note» y un fondo ámbar. El cliente nunca las ve: las filtra el backend. Para el cliente, los mensajes del personal llevan la etiqueta «Support team».
- El personal elige en el compositor entre «Reply to customer» e «Internal note». El modo nota cambia de color y avisa de que solo lo ve el personal.
- `Ctrl`+`Enter` envía. Un mensaje vacío muestra el error junto al campo.
- Se pueden adjuntar archivos al comentario. El navegador avisa de tipo, tamaño y número (ADR-0009), pero quien decide es el servidor.
- Un ticket cerrado solo acepta notas internas. Al cliente se le muestra un aviso con «New request».

**Formulario de creación**
- Campos: asunto (máximo 200, con contador) y descripción (máximo 20 000, con contador).
- Prioridad Low, Medium o High solo para el personal (VD-040).
- Archivos opcionales.
- Al enviar con errores, aparece un resumen enlazado arriba, recibe el foco y cada campo muestra su error.
- Al crear, se va al ticket nuevo y aparece un aviso «Ticket #id created».

**Movimiento y accesibilidad**
- Al abrir un ticket o el formulario, el foco va al título o al primer campo. Al volver, el foco regresa a la fila de origen.
- Los avisos usan `role="status"`.
- El contenido nuevo aparece con un desplazamiento de 4 px y un fundido de 180 ms. Las duraciones son 0 con `prefers-reduced-motion`.

## Fuera de esta disposición

- «Anterior / siguiente» entre tickets: se añade si con el uso hace falta.
- Pasar a Split más adelante sería posible reutilizando los componentes, porque las rutas no cambian.
