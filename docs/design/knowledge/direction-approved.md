# Biblioteca de conocimiento: disposición aprobada

- **Fecha:** 2026-12-23
- **Historia:** VD-S3-07 · **Marco:** alternativa D del Application Shell ([`../shell/direction-approved.md`](../shell/direction-approved.md), VD-031) y las piezas de la [disposición Page de los tickets](../tickets/direction-approved.md)
- **Prototipo de referencia:** [`dir-1-page.html`](dir-1-page.html). Capturas: `screenshots/k1-admin.png`, `k1-doc.png`, `k1-agent.png`, `k1-customer-dark.png`, `new-article.png`, `new-pdf.png`, `m1.png`.

## Qué se mostró

Tres disposiciones clicables con los mismos datos de ejemplo y las reglas del backend de VD-S3-02 a VD-S3-06 ([`index.html`](index.html)):
- **1 Page:** tabla y una página por documento.
- **2 Editor:** lista y documento siempre editable.
- **3 Shelves:** tarjetas por visibilidad y el documento en un segundo canvas.

## Elección del responsable

Recomendación presentada: la disposición 1. Motivos:
- Es coherente con los tickets y reutiliza la tabla, la columna de propiedades y los formularios.
- Da una URL por documento, que el asistente del Sprint 4 podrá citar como fuente.
- El paso de más para editar importa poco, porque se edita con poca frecuencia.

Respuesta del responsable (literal):

> «sí, haz commit y empieza con la disposición Page»

## Descripción de la disposición Page

**Rutas** (dentro del shell, `/o/:organizationId`):
- `knowledge`: la biblioteca. Se llama «Knowledge» para el personal y «Help articles» para los clientes.
- `knowledge/new`: nuevo artículo (solo `knowledge:manage`).
- `knowledge/upload`: subir un PDF (solo `knowledge:manage`).
- `knowledge/:documentId`: el documento.

Para quien gestiona la biblioteca, la barra superior muestra «Upload PDF» y «New article».

**Biblioteca**
- Tabla para quien gestiona: título (con icono de tipo y «Article» o «PDF · tamaño»), visibilidad, estado de publicación, indexación y fecha de actualización.
- El personal ve título, visibilidad y fecha; el cliente, título y fecha.
- Filtros solo para quien gestiona: «All», «Published», «Drafts» y «Needs attention» (indexación fallida), con recuentos.
- Búsqueda por título en el navegador: la API devuelve la biblioteca completa.
- Cada fila se abre entera con un clic; el título es el enlace.
- Estados de carga (esqueleto), vacío (mensaje por rol y filtro) y error (con «Try again»).
- Mientras algún documento esté en `PENDING` o `PROCESSING`, la lista se vuelve a pedir cada pocos segundos para mostrar el avance.

**Documento**
- Arriba, el enlace «volver» a la biblioteca. La barra superior muestra la ruta `Knowledge / título`.
- La cabecera muestra el tipo, la publicación (solo quien gestiona), la visibilidad (solo el personal), el título y la línea «Updated …», con el autor solo para quien gestiona.
- Contenido a la izquierda: el texto del artículo en párrafos o una tarjeta del PDF con «Download».
- A la derecha, solo para quien gestiona, una columna de ajustes de 272 px que pasa arriba por debajo de 1080 px:
  - **Publicación:** «Publish» o «Move to drafts», con la explicación de quién lo ve.
  - **Visibilidad:** un selector.
  - **Indexación:** estado, fecha, motivo del fallo y «Try again» o «Index again».
  - Datos de autor, creación y actualización.
  - «Delete document», con confirmación en línea, que se puede cancelar con `Esc`.
- «Edit» (artículos) o «Rename» (PDF) cambia el contenido por un formulario en el sitio. Para un PDF, «Replace file» va en la tarjeta del archivo.
- Guardar un título, texto o archivo nuevo avisa de que se vuelve a indexar; publicar o cambiar la visibilidad, no (VD-048).

**Formularios**
- **Nuevo artículo:** título (máximo 200, con contador), texto (máximo 100 000, con contador) y visibilidad («Internal» por defecto). Se crea como borrador.
- **Subir PDF:** archivo (PDF de hasta 20 MB), título opcional (si falta, el nombre del archivo) y visibilidad.
- Al enviar con errores, aparece arriba un resumen enlazado que recibe el foco, y cada campo muestra su error. El servidor decide en última instancia (tipo por contenido, tamaño).
- Al crear, se va al documento y aparece un aviso.

**Movimiento y accesibilidad**
- Al abrir un documento o un formulario, el foco va al título o al primer campo.
- Los avisos usan `role="status"`.
- El contenido nuevo aparece con un desplazamiento de 4 px y un fundido de 180 ms.
- El punto de «Indexing» late suavemente.
- Todo se desactiva con `prefers-reduced-motion`.

## Notas de implementación (VD-S3-07)

- La columna de ajustes pasa arriba por debajo de 1081 px (`max-xl`, los puntos de corte de `theme.css`), como en los tickets.
- En la tabla de quien gestiona, visibilidad y fecha se ocultan por debajo de 1081 px para que quepan título, estado e indexación; para el resto de roles se ocultan solo en móvil.
- Los filtros se desplazan en horizontal en móvil en lugar de partirse.
- El filtro y la búsqueda quedan en la dirección (`?filter=drafts&q=…`), así que volver atrás los conserva.
- Quien no gestiona la biblioteca y abre `knowledge/new` o `knowledge/upload` ve por qué no puede usarlas; el servidor respondería 403 de todos modos.
- La biblioteca y el documento se vuelven a pedir cada 4 s mientras algo espera o se indexa, solo para quien ve la indexación.

## Fuera de esta disposición

- Búsqueda en el texto y paginación: se añadirán si la biblioteca crece.
- Edición enriquecida (Markdown): el texto es plano, con párrafos separados por una línea en blanco.
