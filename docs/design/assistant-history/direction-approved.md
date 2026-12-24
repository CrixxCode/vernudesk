# Historial del asistente: forma aprobada

- **Fecha:** 2026-12-24
- **Historia:** VD-S5-13, con [ADR-0015](../../adr/0015-historial-de-conversaciones-del-asistente.md) (VD-052). Se suma al [hilo](../assistant-thread/direction-approved.md) de VD-S5-12, que sigue vigente salvo en lo que se describe aquí.
- **Prototipo de referencia:** [`dir-a-list.html`](dir-a-list.html).
- **Capturas de la implementación** (con la API simulada): en `screenshots/`, `impl-list.png`, `impl-confirm.png`, `impl-unavailable-source.png`, `impl-full.png`, `impl-list-es-dark-mobile.png` e `impl-empty-es-dark-mobile.png`.
- **Capturas con el backend y Gemini reales** (español, tema claro): `real-list.png`, `real-opened.png`, `real-list-current.png` y `real-confirm.png`.

## Qué se mostró

Dos prototipos clicables con los mismos datos ([`index.html`](index.html)):
- **A · Lista dentro del panel** (recomendado): el botón «Conversations» sustituye el hilo por la lista.
- **B · Menú y hoja:** un menú con las recientes y una hoja sobre el panel para gestionarlas.

## Elección del responsable

Respuesta literal:

> «la lista dentro del panel, antes del correo, impleméntala»

## Descripción

**Cabecera del hilo**
- Icono, «Assistant» y la etiqueta «AI».
- El botón «Conversations», con icono de reloj, abre la lista.
- Si hay mensajes, aparece «New conversation».
- El botón de cerrar.

**Lista**
- **Cabecera:** «Back to the conversation» (flecha), el título «Conversations», «New conversation» y cerrar. No hay cuadro de pregunta.
- **Búsqueda por título:** ignora mayúsculas y acentos y tiene un botón para borrar el texto. <kbd>Esc</kbd> en el campo borra la búsqueda; en el resto de la lista, vuelve al hilo; con una confirmación abierta, la cancela.
- **Grupos:** Today, Yesterday, Previous 7 days y Earlier, según el día del último mensaje en la hora local.
- **Filas:**
  - el título, que es la primera pregunta cortada a 80 caracteres, y en una línea, por ejemplo, «12 minutes ago · 4 questions», con `Intl.RelativeTimeFormat` en el idioma de la interfaz;
  - la conversación abierta se resalta y lleva «Open now»;
  - el botón de borrar aparece al pasar el puntero o con el foco, y siempre en pantallas táctiles.
- **Borrar:** una o todas, siempre con una confirmación en línea que nombra lo que se borra («This can't be undone»).
  - El foco va primero a «Cancel».
  - Tras borrar, pasa a la fila siguiente, o a la búsqueda, o al botón del estado vacío.
  - Si se borra la conversación abierta, el hilo se vacía.
- **Estados:**
  - carga, con cuatro filas de esqueleto;
  - sin conversaciones, con un botón «New conversation»;
  - sin coincidencias, con «Clear search»;
  - error al cargar, con «Try again»;
  - error al abrir una conversación.
- **Pie:** «Kept for 30 days after the last message. Only you can see them.» y «Delete all».

**Conversación abierta**
- Los turnos guardados forman el hilo. La evidencia de la última respuesta queda abierta y el foco va a la caja de pregunta.
- Arriba aparece «From your history · last message 3 days ago», que desaparece al preguntar.
- Una fuente que ya no está disponible:
  - en su pestaña dice «Not available», en cursiva y con el número en gris;
  - su pasaje lo explica: «The document was changed or unpublished, or you can't read it now. The answer stays as it was given.»;
  - el resumen de la evidencia lo cuenta («· 1 unavailable»).
- **Avisos:** con 409, «This conversation is full»; con 404 al continuar, «This conversation isn't available anymore». Los dos ofrecen «New conversation».
- **Pie del panel:** añade «Your conversations are kept for 30 days and only you can see them».
- **Panel vacío:** el consejo «If nothing you can read covers it…» se sustituye por «Your conversations are saved for 30 days. Open them from Conversations.».

**Movimiento** (criterio de `emil-design-eng`)
- La lista entra con un deslizamiento corto (8 px y opacidad, 180 ms, *ease-out*), para que el panel se lea como un mismo lugar con dos vistas.
- Las confirmaciones usan `vd-swap-in`, y el botón de borrar aparece con un fundido de 120 ms.
- Solo se animan `transform` y `opacity`. Con `prefers-reduced-motion` no hay animación.

## Auditoría `web-design-guidelines` (2026-12-24)

Revisados `assistant-panel.html`, `assistant-panel.ts`, `assistant-rules.ts` y `styles/components/assistant.css` contra las reglas vigentes de Vercel.

**Corregido**
- «Delete all 1 conversations?»: con una sola conversación, el texto pasa a «Delete your only conversation?».

**Cumple**
- Botones de solo icono con `aria-label`: volver, nueva, cerrar, conversaciones, borrar (con el título) y borrar la búsqueda.
- Campo de búsqueda: etiqueta que lo envuelve, `name`, `autocomplete="off"`, `spellcheck="false"` y marcador terminado en «…».
- Cambios asíncronos anunciados en la región `role="status"`; jerarquía `h2` y `h3`.
- Foco visible, incluso dentro de las filas, y confirmación antes de cualquier borrado.
- Comillas tipográficas, «Loading conversations…» y `tabular-nums` en las fechas.
- Títulos largos truncados con `min-w-0`, y `wrap-anywhere` en las confirmaciones.
- Como mucho 50 filas, así que no hace falta virtualizar.
- Fechas con `Intl`; animaciones con `prefers-reduced-motion` y sin `transition: all`.

**No aplicado, con motivo**
- **La vista no se refleja en la URL.** El panel no tiene rutas propias desde VD-S4-08 (alternativa D, VD-031), y la conversación abierta tampoco va en la dirección.
- **Title Case en botones y encabezados.** Toda la interfaz usa mayúscula solo al inicio, en todas las vistas, como ya se dejó sin aplicar en la auditoría del [hilo](../assistant-thread/direction-approved.md).
