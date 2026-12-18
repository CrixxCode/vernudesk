# Application Shell: dirección aprobada

- **Fecha:** 2026-12-18
- **Historia:** VD-S1-10 · **Decisión:** VD-031 · **Resuelve:** P-17 (descripción de la «alternativa D»)
- **Prototipo de referencia:** [`dir-2-canvas.html`](dir-2-canvas.html) (con los cambios pedidos ya aplicados). Capturas: `screenshots/d2-light.png`, `d2-org-menu.png`, `d2-dark-ai.png`, `d2-collapsed.png`, `d2-collapsed-dark-menu.png`, `m2.png`, `m2-nav.png`.

## Qué se mostró

Tres direcciones completas y clicables, con la misma marca, los mismos datos y la misma navegación por rol ([`directions.md`](directions.md), [`index.html`](index.html)): **1 Console**, **2 Canvas** y **3 Rail**.

## Elección del responsable (literal)

> «me gusta la 2 (Canvas), pero intercambiaría el selector de organizacion el logotipo de Vernudesk, es decir, cambiarlos de posicion»

Ajustes posteriores del responsable, el mismo día (literal):

> «pero ahora necesito que al colapsar el menu no desaparezca completamente, queden solo los iconos, además, utiliza el formato de la tabla de "console"»

**Supuesto registrado:** esta elección es la descripción de la «alternativa D» de VD-031. No consta en el repositorio una alternativa D anterior distinta. Si existiera, habría que registrar una decisión nueva que sustituya a VD-031.

## Descripción de la alternativa D (Canvas con los cambios aplicados)

**Estructura**
- El **sidebar** va sobre el marco de la ventana, sin borde. De arriba abajo:
  1. el **logotipo** VernuDesk (símbolo Axis y nombre);
  2. la **navegación** de la organización activa, agrupada en «Support» y «Organization»;
  3. la **cuenta** (avatar y nombre), con un menú hacia arriba para el tema (sistema, claro, oscuro) y el cierre de sesión;
  4. **abajo del todo, el selector de organización**: inicial en violeta, nombre y rol en esa organización. Su menú se abre hacia arriba, lista todas las membresías con su rol e indica que se entra en una organización por invitación.
- El **trabajo** ocupa un lienzo elevado (superficie, borde fino y radio de 12 px) separado 8 px del marco. Su barra superior lleva el conmutador del sidebar, la ruta (nombre de la organización solo cuando el sidebar está colapsado, y la página), el botón «Ask» del asistente (tecla `J`) y la acción principal: «New ticket» para el personal, «New request» para el cliente.
- Los títulos de página son grandes (30 px). Las tablas usan el formato de «Console»: caja con borde fino, esquinas de 8 px y fondo de superficie.

**Sidebar colapsable**
- Al colapsar (botón o tecla `[`), el sidebar se reduce a una **columna de iconos** de 60 px: el símbolo Axis, los iconos de navegación (con una línea entre grupos), el avatar de la cuenta y la inicial de la organización.
- Cada icono muestra su nombre al pasar el puntero o al recibir el foco del teclado. Los menús de cuenta y organización se siguen abriendo desde ahí, y el nombre de la organización pasa a la barra superior del lienzo.
- En móvil (≤ 760 px) es un cajón lateral con el fondo oscurecido.

**Experiencia por rol**
- La navegación muestra solo lo que permite el rol en la organización activa (matriz v1, ADR-0006): ver la tabla de [`directions.md`](directions.md).
- Al cambiar de organización, la navegación cambia en el acto.
- Ocultar entradas solo mejora la navegación; la autorización se comprueba siempre en el backend.

**Asistente IA bajo demanda**
- Se abre como **segundo lienzo** a la derecha del principal, con el mismo radio y borde, y estrecha el lienzo principal en lugar de taparlo. Se cierra con `Esc` o con su botón.
- En móvil ocupa la pantalla completa.
- Hasta el Sprint 4 es solo un contenedor: en el prototipo, la conversación es un ejemplo.

**Común**
- Tokens de `brand-tokens.css`, Geist, temas claro y oscuro con la misma prioridad, y transiciones de 120–180 ms que respetan `prefers-reduced-motion`.
- Foco visible y nombres accesibles en los botones de solo icono. `Esc` cierra menús, cajón y asistente.

## Decidido al implementar (2026-12-18)

- VD-S1-10 se queda en el Sprint 1 (confirmado por el responsable: «sí, en el Sprint 1, y solo Members, Invitations e inicio»).
- Entradas del menú en el Sprint 1: Home (todos los roles), Members (`members:read`) e Invitations (`invitations:read`). Las de tickets, conocimiento, dashboard y auditoría se añadirán con sus historias.
- El estado colapsado y el tema se recuerdan en `localStorage` (`vd-sidebar-collapsed`, `vd-theme`) como preferencias de visualización del navegador; nunca datos de sesión (VD-033). *Provisional.*
- El contenido de las páginas se centra en el lienzo (ancho máximo de 1180 px) en lugar de quedar anclado a la izquierda como en el prototipo; Home ocupa ese mismo ancho. Pedido por el responsable el 2026-12-18.
- Implementación: `frontend/src/app/shell/` y `frontend/src/styles/shell.css`.
