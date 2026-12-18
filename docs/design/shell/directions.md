# Application Shell: tres direcciones (VD-S1-10, P-17)

> **Estado: ELEGIDA la 2 · Canvas (2026-12-18)**, con el logotipo arriba, el selector de organización abajo, colapsado a iconos y tablas con el formato de Console. Ver [`direction-approved.md`](direction-approved.md). La ficha de Canvas de abajo describe la versión original. Nada está implementado en Angular todavía.

## Cómo verlas

Abrir en el navegador [`index.html`](index.html) (comparativa con capturas) o directamente:

- [`dir-1-console.html`](dir-1-console.html)
- [`dir-2-canvas.html`](dir-2-canvas.html)
- [`dir-3-rail.html`](dir-3-rail.html)

Qué probar en las tres: cambiar de organización (la navegación se adapta al rol de esa membresía), colapsar el sidebar (botón o tecla `[`), abrir el asistente (botón o `J`, se cierra con `Esc`), el tema en el menú de la cuenta (sistema, claro, oscuro) y una ventana estrecha (móvil). La píldora inferior cambia de dirección; no forma parte del producto.

## Encargo común (igual para las tres)

- **Qué es:** la estructura permanente de la aplicación tras iniciar sesión en una organización. Sustituirá la página provisional `/o/:organizationId`.
- **Requisitos de VD-031:** sidebar colapsable, navegación adaptada al rol en la organización activa y asistente IA como panel lateral bajo demanda (sin funcionalidad hasta el Sprint 4).
- **Marca:** tokens de `frontend/src/styles/brand-tokens.css`, Geist y el símbolo Axis; «Quiet Intelligence»; referencia visual `docs/design/login_mockup.png`.
- **Datos iguales en las tres:** una cuenta (Alex Rivera) con cuatro membresías: Northwind Support (`AGENT`), Demo Organization (`OWNER`), Harbor Logistics (`ADMIN`) y Lumen Clinics (`CUSTOMER`). Tickets, miembros, invitaciones y la conversación del asistente son **datos de ejemplo** y están marcados como tales.
- **Navegación por rol (matriz v1, ADR-0006):**

| Entrada | Permiso | OWNER | ADMIN | AGENT | CUSTOMER |
|---|---|:-:|:-:|:-:|:-:|
| Inbox | `tickets:read_all` | ✔ | ✔ | ✔ | — |
| My requests | `tickets:read_own` | — | — | — | ✔ |
| Dashboard | `dashboard:read` | ✔ | ✔ | ✔ | — |
| Knowledge | `knowledge:read_internal` | ✔ | ✔ | ✔ | — |
| Help center | `knowledge:read_shared` (sin `read_internal`) | — | — | — | ✔ |
| Members | `members:read` | ✔ | ✔ | ✔ | — |
| Invitations | `invitations:read` | ✔ | ✔ | — | — |
| Audit log | `audit:read` | ✔ | ✔ | — | — |
| Asistente | `assistant:use` | ✔ | ✔ | ✔ | ✔ |

  El botón principal dice «New ticket» al personal y «New request» al cliente. **Propuesta**, no decisión: los nombres y la agrupación («Support», «Organization») se pueden cambiar. Ocultar entradas solo mejora la navegación; la autorización sigue en el backend.
- **Textos de interfaz en inglés**, como el resto del frontend (provisional, VD-S1-09).

## Las tres direcciones

Se diferencian en la estructura (dónde vive cada cosa y cómo se colapsa), no en la paleta: las tres usan la misma marca.

### 1 · Console

| | |
|---|---|
| Origen | La ventana de producto dibujada en el login (`login_mockup.png`): sidebar oscuro, lista en el centro y panel de IA a la derecha. |
| Estructura | Tres columnas: sidebar Vernu Black en los dos temas, área de trabajo clara y el asistente como tercera columna que **empuja** el contenido. |
| Colapsado | Queda un riel de iconos de 68 px con descripciones emergentes; el selector de organización se reduce a su inicial. |
| Organización | Selector bajo el logotipo con nombre y «Your role: Agent»; menú con todas las membresías y su rol. |
| Dónde arriesga | El contraste entre el sidebar oscuro y el área clara, con un indicador violeta en la entrada activa. |
| A favor | Coherencia total con la promesa visual del login; el asistente nunca tapa el trabajo. |
| En contra | Con el asistente abierto en 1280–1440 px la tabla se estrecha; es la más «estándar» de las tres. |

### 2 · Canvas

| | |
|---|---|
| Origen | «Quiet Intelligence» aplicado literalmente; referencias de marca Linear y Vercel (no se tomaron capturas de ellas). |
| Estructura | El sidebar se apoya sobre el marco, sin borde; el trabajo vive en un lienzo elevado con esquinas de 12 px. El asistente se abre como **segundo lienzo** al lado. |
| Colapsado | El sidebar desaparece por completo y **reaparece flotando** al llevar el puntero al borde izquierdo; el nombre de la organización pasa a la barra superior. |
| Organización | Bloque superior con la inicial en violeta, nombre y rol; mismo menú de membresías. |
| Dónde arriesga | El lienzo y los títulos de página más grandes (30 px): el contenido manda, el marco se calla. |
| A favor | La más tranquila y la que más espacio deja al contenido al colapsar. |
| En contra | Al colapsar no queda ningún icono visible (solo el botón y el borde); depende de que el usuario descubra el gesto del borde. |

### 3 · Rail

| | |
|---|---|
| Origen | El propio modelo de VernuDesk: una cuenta con membresías en varias organizaciones y un rol distinto en cada una (VD-010). |
| Estructura | Riel violeta muy oscuro con **una ficha por organización**; a su lado, el sidebar de la organización activa con «Your role here: Agent». El asistente **flota** sobre el trabajo sin moverlo. |
| Colapsado | Se oculta el sidebar de la organización; el riel queda siempre, así que cambiar de organización sigue a un clic. |
| Organización | Siempre visible en el riel; al cambiar, el sidebar se transforma con una transición corta que hace evidente el cambio de rol. |
| Dónde arriesga | El riel con las fichas: hace visible el multiempresa y el rol por organización. |
| A favor | La que mejor explica el producto (aislamiento por organización, rol propio en cada una). |
| En contra | Con una sola organización el riel aporta poco (la mayoría de clientes tendrán una); el asistente flotante tapa parte de la tabla. |

## Común a las tres

- Móvil (≤ 760 px): el sidebar pasa a cajón con fondo oscurecido y el asistente ocupa la pantalla completa.
- Accesibilidad: foco visible, nombres accesibles en botones de solo icono, `aria-current` en la entrada activa, `aria-expanded` en los conmutadores, `Esc` cierra menús, cajón y asistente, y el asistente queda `inert` mientras está cerrado. Transiciones de 120–180 ms que respetan `prefers-reduced-motion`.
- El estado de colapsado se guarda localmente en el prototipo; en Angular se decidiría aparte (nada de sesión en `localStorage`).

## Verificación

| Comprobación | Resultado |
|---|---|
| Recorrido automático en Chrome sin interfaz (CDP): colapsar, `J`, `Esc`, cambiar a `CUSTOMER` y `OWNER`, navegar, tema oscuro y enviar al asistente | PASÓ en las tres, sin errores de consola |
| Navegación por rol | `AGENT`: inbox, dashboard, knowledge, members · `CUSTOMER`: requests, help · `OWNER`: además invitations y audit |
| Capturas 1440×900 (claro, oscuro con asistente, colapsado) y 390×844 con emulación móvil | Hechas, en `screenshots/` |
| `design_lint.py check` de la skill huashu-design | NO EJECUTADO: requiere Playwright para Python, no instalado |
| Auditoría `web-design-guidelines` | NO EJECUTADO: se hará sobre la dirección elegida, ya en Angular |

**Proceso simplificado:** la skill huashu-design pide seis bocetos previos y capturas de referencias reales antes de las tres versiones completas. Aquí se hicieron directamente las tres versiones completas, sin bocetos ni capturas de Linear o Vercel.
