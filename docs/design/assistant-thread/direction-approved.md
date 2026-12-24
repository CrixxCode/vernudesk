# Hilo del asistente: forma aprobada

- **Fecha:** 2026-12-24
- **Historia:** VD-S5-12, con [ADR-0014](../../adr/0014-conversacion-del-asistente.md) (VD-051). Sustituye en parte la [disposición Evidence](../assistant/direction-approved.md) de VD-S4-08: la cabecera, el panel vacío, la sesión y la evidencia pasan a describirse aquí. El resto sigue vigente: respuesta, citas, estados, caja de pregunta y movimiento.
- **Prototipo de referencia:** [`dir-a-inline.html`](dir-a-inline.html).
- **Capturas de la implementación** (con la API simulada): `screenshots/impl-1-thread.png`, `impl-2-older-open.png`, `impl-3-memory-dark.png`, `impl-4-mobile.png` e `impl-5-es.png`. Con el backend y Gemini reales: `real-1-gemini-thread.png` y `real-2-gemini-older-open.png`.

## Qué se mostró

Dos prototipos clicables con los mismos datos y las reglas de ADR-0014 ([`index.html`](index.html)):
- **A · Evidence per answer** (recomendado): cada respuesta conserva su bloque de evidencia, abierto en la más reciente y plegado a una línea en las anteriores.
- **B · Shared evidence**: una banda de evidencia fija sobre la caja de pregunta, para la respuesta seleccionada.

## Elección del responsable

Respuesta literal:

> «la evidencia bajo cada respuesta, impleméntala»

## Descripción

**Cabecera**
- Icono, «Assistant» y la etiqueta «AI».
- Si hay mensajes, el botón «New conversation» (icono de lápiz). Vacía el hilo y lo anuncia («New conversation started.»). El foco vuelve a la caja y se conserva lo que estuviera escrito. Sustituye al menú «Earlier questions».
- El botón de cerrar.

**Hilo**
- Cada turno muestra la pregunta en una burbuja a la derecha, con «You asked:» oculto para los lectores de pantalla, y debajo la respuesta o el estado.
- Una pregunta nueva desplaza el hilo hasta su turno, sin animación del desplazamiento.
- **Memoria:** el panel envía como historial los últimos 4 turnos terminados, es decir, respondidos, de conversación o sin evidencia. Antes del primero de ellos aparece la línea «Messages above aren't sent with your next question». Los turnos con error, límite o pregunta no válida no se envían.
- **Respuesta con fuentes:** el texto con sus citas y, debajo, el bloque «Evidence», un botón con el recuento y una flecha que gira.
  - Está abierto en la respuesta más reciente y plegado en las anteriores.
  - Al abrirlo se ven las pestañas y el pasaje, como en VD-S4-08.
  - Cada respuesta recuerda su pestaña.
  - Pulsar una cita de una respuesta anterior abre su bloque, selecciona la pestaña y tiñe el pasaje.
- **Conversación** (`CONVERSATION`): el texto y la nota «Conversation · no sources needed», sin bloque de evidencia.
- Los estados sin evidencia, límite, no disponible, 403, 404 y 400 no cambian.

**Panel vacío**
- La primera indicación ahora dice que se pueden hacer seguimientos y que el asistente recuerda los últimos 4 mensajes.

**Caja de pregunta**
- Con mensajes, el texto de ejemplo es «Ask another question…» («Haz otra pregunta…»); sin ellos, «Ask a question…». El prototipo decía «Ask a follow-up or something new…», que en español ocupaba dos líneas en la caja.

**Sesión**
- Sigue solo en memoria: se pierde al recargar o al cambiar de organización.
- Una respuesta que llega después de «New conversation» o de cambiar de organización se descarta.
- El historial se envía sin las fuentes; el servidor quita las citas y lo recorta (ADR-0014).

## Cambios respecto al prototipo

- Sin la barra de frases de ejemplo del prototipo, que solo servía para recorrerlo.
- El contenedor de la evidencia es un `div` con un botón que la pliega, no una `section`, porque cada respuesta tendría una región con el mismo nombre.
- La línea de memoria no usa `role="separator"`, para que se lea su texto.

## Auditoría (`web-design-guidelines`)

Corregido:
- La línea de memoria con `role="separator"`: los lectores de pantalla no leen el texto de un separador.
- `aria-controls` del botón de la evidencia, que apuntaba a un elemento que no existe cuando está plegada.
- Encontrado al probar con Gemini real: con varios turnos, la página entera mostraba una barra de desplazamiento. Los textos ocultos para lectores de pantalla («You asked:», «Source n:») usan `position: absolute`. Como la zona del hilo no estaba posicionada, se colocaban respecto a la página, más abajo de la pantalla, y la alargaban. Al centrar una pregunta nueva, el navegador desplazaba también la página. Ahora la zona del hilo es `relative`.
- Con el panel cerrado, la página tenía barras de desplazamiento horizontal y vertical, incluso sin mensajes. Era un fallo heredado de VD-S4-08: la etiqueta oculta de la caja y el aviso para lectores de pantalla quedaban 22 px a la derecha de la pantalla. Ahora el contenedor del panel en el shell también es `relative`.

No aplicado, con motivo:
- **Mayúsculas en títulos y botones (Title Case):** la interfaz usa mayúscula solo al inicio, en todas las vistas.
- **Comillas tipográficas en los apóstrofos:** el resto de los textos traducidos usa el apóstrofo recto, y cambiarlo en una sola vista lo haría incoherente.
- **Estado en la dirección (URL):** el hilo vive solo en memoria por decisión (ADR-0014, 1.A).
