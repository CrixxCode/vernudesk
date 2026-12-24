# Panel del asistente: disposición aprobada

- **Fecha:** 2026-12-23
- **Historia:** VD-S4-08 · **Marco:** segundo canvas de la alternativa D del Application Shell ([`../shell/direction-approved.md`](../shell/direction-approved.md), VD-031), con las fuentes enlazadas a la [disposición Page del conocimiento](../knowledge/direction-approved.md)
- **Sustituida en parte el 2026-12-24** por el [hilo con la evidencia bajo cada respuesta](../assistant-thread/direction-approved.md) (VD-S5-12): cabecera, panel vacío, sesión y evidencia. El resto sigue vigente.
- **Prototipo de referencia:** [`dir-3-evidence.html`](dir-3-evidence.html). Capturas: `screenshots/a3-staff.png`, `b3-customer-dark.png`, `c3-unavailable.png`, `m3.png`.

## Qué se mostró

Tres disposiciones clicables con los mismos datos de ejemplo y las reglas del backend de VD-S4-03 a VD-S4-07 ([`index.html`](index.html)):
- **1 Thread:** una conversación, con las fuentes agrupadas por documento bajo cada respuesta.
- **2 Brief:** una respuesta a la vez, con tarjetas de fuente y la lista «Earlier in this session».
- **3 Evidence:** la respuesta y, debajo, los pasajes citados en pestañas; las citas del texto seleccionan su pasaje.

## Elección del responsable

Primera recomendación presentada: la 2, porque el backend responde cada pregunta por separado y un chat sugiere una conversación con memoria. El responsable preguntó cuál recomendar entre la 1 y la 3. Se recomendó la 3:
- Encaja con el backend: una pregunta y su respuesta.
- Pone en primer plano las citas verificadas de VD-S4-06.
- Explica bien la falta de evidencia.

También se propusieron dos ajustes: en las pestañas, el número de cita y la página, y el título solo dentro del pasaje.

Respuesta del responsable (literal):

> «sí, construye Evidence con esos ajustes»

## Descripción de la disposición Evidence

**Lugar:** el panel lateral del shell (`#vd-assistant`), que se abre con «Ask» o con `J` y se cierra con `Esc` o con la X. En el móvil ocupa la pantalla. El componente es `AssistantPanel` (`frontend/src/app/assistant/`).

**Cabecera**
- Icono, título «Assistant» y la etiqueta «AI».
- Con dos preguntas o más, un botón de historial abre el menú «Earlier questions» (Angular Aria). El menú lista las preguntas de la sesión, la más reciente primero, con la abierta marcada.
- El botón de cerrar.

**Panel vacío**
- Título «Answers you can check» y de dónde salen las respuestas según el rol: documentos publicados, internos incluidos, para el personal; artículos compartidos para el cliente.
- Tres indicaciones:
  - cada pregunta va sola;
  - cada respuesta muestra sus pasajes;
  - sin evidencia, el asistente lo dice.

**Pregunta en curso**
- «You asked» y la pregunta.
- Un esqueleto con «Searching {organización}'s knowledge…».
- El botón de enviar, desactivado y con un indicador de carga. Solo hay una pregunta en curso a la vez.

**Respuesta**
- Párrafos y listas: las viñetas Markdown que escribe Gemini (`*`, `-`, `•`, `1.`) se muestran como listas; el resto del Markdown, como texto (nunca como HTML). Cada cita `[n]` es un botón con su número; su nombre accesible es «Source n: título, page p».
- Debajo, «Evidence» con el recuento («3 passages · 2 documents») y una pestaña por fuente, en el orden del servidor.
- Las pestañas (Angular Aria, con flechas) muestran el número y una etiqueta corta:
  - la página de un PDF («p. 4»);
  - el título de un artículo citado una vez;
  - «Passage 2» si el mismo artículo se cita varias veces.
- El título completo va dentro del pasaje y, oculto a la vista, en la pestaña para los lectores de pantalla.
- El pasaje muestra:
  - el documento con su icono;
  - dónde está («PDF · page 4» o «Article»);
  - el texto citado;
  - «Open PDF» u «Open article», que lleva a `knowledge/:documentId`.
- Pulsar una cita selecciona su pestaña, acerca el pasaje y lo tiñe un momento.

**Estados**
- **Sin evidencia** (`NO_EVIDENCE`):
  - «No answer in {organización}'s knowledge base» para el personal y «… help articles» para el cliente;
  - el motivo, sin inventar nada;
  - «New request» (solo el cliente);
  - «Browse knowledge» o «Browse help articles».
- **Límite** (429): un mensaje por límite (`MEMBER_DAILY`, `ORGANIZATION_DAILY`, `GLOBAL_MINUTE`, `GLOBAL_DAILY`) y cuándo volver a preguntar. La hora sale de `retryAt` en la zona horaria del navegador: «in a minute», «at 9:00 PM», «tomorrow at 12:00 AM».
- **No disponible** (503, sin conexión u otro error del servidor): «Try again» repite la misma pregunta en lugar de la fallida.
- **403, 404 y 400**: mensajes propios (el rol no puede usarlo, la organización ya no está disponible, la pregunta no se pudo enviar).

**Caja de pregunta**
- Etiqueta oculta, texto de ejemplo «Ask a question…» y botón de enviar.
- `Enter` envía y `Shift+Enter` añade una línea.
- La caja crece hasta unas cinco líneas.
- Desde 800 caracteres muestra el recuento. Por encima de 1000 (contados como el servidor, tras quitar los espacios de los extremos) marca el error y no envía.
- Debajo, siempre: «AI answers can be wrong: check the sources. Questions go to Google Gemini's free tier, so use demo data only.»

**Sesión**
- Vive en el componente: se pierde al recargar o al cambiar de organización, y no se guarda en el navegador.
- Una respuesta que llega después de cambiar de organización se descarta.
- El panel solo envía la pregunta y el idioma de la interfaz (`en` o `es`). Todo lo demás lo decide el servidor.

**Movimiento y accesibilidad**
- Al abrir el panel, el foco va a la caja de pregunta en escritorio y al botón de cerrar en el móvil, donde el teclado taparía el panel.
- Una región `role="status"` anuncia cada resultado sin mover el foco.
- Cada estado nuevo entra con el fundido y desplazamiento de 4 px de `vd-swap-in` (180 ms).
- El tinte del pasaje es un cambio de color de 700 ms con WAAPI, para que se repita al elegir dos veces el mismo pasaje.
- Con `prefers-reduced-motion` no hay desplazamientos ni pulso del esqueleto.
- En el móvil, la caja usa 16 px para que iOS no amplíe la página.
- Seguir un enlace del panel en el móvil cierra el panel para mostrar la página.

## Cambios respecto al prototipo

- **Sin preguntas sugeridas:** las del prototipo dependían de sus datos de ejemplo y, en una organización real, llevarían a «no evidence». Las sustituyen las tres indicaciones del panel vacío.
- **Menú de historial con Angular Aria** en lugar de una lista propia.
- **Mensajes de límite por tipo:** el prototipo tenía uno solo, con una cifra fija.

## Fuera de esta disposición

- Respuestas en *streaming*, botones de valoración y regenerar respuesta: no están en el alcance del sprint.
- Conversaciones guardadas o con memoria entre preguntas (VD-039).
- Saltar a la página exacta de un PDF: la página del documento solo ofrece descargarlo.
