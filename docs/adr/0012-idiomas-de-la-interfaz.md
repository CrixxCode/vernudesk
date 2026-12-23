# ADR-0012: Interfaz en inglés y español

- **Fecha:** 2026-12-23
- **Estado:** Aceptado el 2026-12-23 (**VD-049**) con todas las opciones recomendadas. Se implementa en `VD-S4-09`.
- **Decisiones relacionadas:** VD-014 y [ADR-0001](0001-adopcion-angular.md) (una sola aplicación Angular), VD-044 (sin librerías nuevas sin decisión), VD-039 (alcance del MVP), [ADR-0005](0005-autenticacion-web-con-sesion-y-csrf.md) (nada de sesión en `localStorage`), VD-047 (asistente gratuito del Sprint 4).

## Contexto

Toda la interfaz está en inglés, con los textos escritos directamente en las plantillas y en algunas constantes de TypeScript (etiquetas de estado, de visibilidad o de navegación). El responsable preguntó si convenía añadir el cambio de idioma antes del Sprint 4 o después.

**Estado real comprobado el 2026-12-23:**

- **Textos:** unos 400 en catorce vistas y en las piezas compartidas (recuento aproximado sobre las plantillas y las constantes; sin contar las pruebas).
- **Fechas y números:** `shared/relative-time.ts` fija `'en'` en `Intl.RelativeTimeFormat`, y unas 27 plantillas usan `DatePipe` o `DecimalPipe` con el `LOCALE_ID` por defecto (`en-US`).
- **Mensajes del servidor:** nueve archivos muestran el `detail` de los errores del backend, que está en inglés.
- **Preferencias en el navegador:** el tema y el estado de la barra lateral ya se guardan en `localStorage`.
- **Pruebas:** unas 227 en Angular, muchas de ellas buscando el texto exacto en inglés.

**Por qué decidirlo ahora:**

- El coste crece con cada vista. El Sprint 4 añade el panel del asistente, y el Sprint 5 los correos y el dashboard.
- Las historias de backend del Sprint 4 (`VD-S4-01` a `VD-S4-07`) no tocan la interfaz, así que no chocan.
- Los correos del Sprint 5 necesitarán saber en qué idioma escribir a cada persona.

**Restricción:** el idioma no está en el MVP (VD-039), así que hace falta la aprobación del responsable.

### Datos externos comprobados el 2026-12-23 (documentación de Angular 22.3.4)

**Compilar un idioma por versión**
- Es la vía principal: `i18n.locales` en `angular.json` y `ng build --localize`. Genera una carpeta por idioma (`/en/`, `/es/`), con `lang` y `baseHref` ajustados.
- El servidor de desarrollo solo sirve **un idioma a la vez**: con varios, avisa y desactiva la localización.
- En producción, el servidor web decide la carpeta según `Accept-Language`.

**Traducciones al arrancar, `loadTranslations()` de `@angular/localize`**
- La API está marcada como **estable**: «si se traduce en tiempo de ejecución».
- Se instala con `ng add @angular/localize --use-at-runtime`.
- **Límite documentado:** cada mensaje se traduce una sola vez, la primera vez que se evalúa. Cambiar de idioma **exige recargar la página**, y cargar traducciones más tarde no cambia lo que ya se tradujo.
- Espera un mapa `id → texto` con el mismo formato que el JSON simple de `ng extract-i18n`.

**Extracción y datos de idioma**
- `ng extract-i18n` exporta en ARB, JSON, XLIFF 1.2 y 2, y XMB.
- Los formatos de fecha y número de otro idioma se importan desde `@angular/common/locales/global/<idioma>`.
- `LOCALE_ID` puede proporcionarlo la propia aplicación.

**Lo que la documentación no dice** (se comprueba al implementar):
- cómo se comportan las constantes de TypeScript que se evalúan al importar un módulo;
- cómo funciona en las pruebas con el *builder* `@angular/build:unit-test`;
- si el JSON exportado sirve sin transformarlo.

## Opciones

### 1. Mecanismo de traducción

| Opción | Cómo funciona | A favor | En contra |
|---|---|---|---|
| **A. `@angular/localize`, una versión por idioma** | Se compila una carpeta por idioma; cambiar de idioma es ir a `/es/` o `/en/` | Oficial; sin coste en ejecución | `ng serve` solo muestra un idioma a la vez; el despliegue (P-9) tiene que servir dos carpetas y redirigir |
| **B. `@angular/localize` con traducciones al arrancar** | Una sola versión; antes de arrancar Angular se cargan las traducciones del idioma elegido; cambiar de idioma recarga la página | Oficial y estable; sin librería de terceros (VD-044); ambos idiomas en `ng serve`; el código sigue con los textos en inglés, que hacen de identificador | Cambiar de idioma recarga; hay que arrancar la aplicación después de cargar las traducciones |
| C. Transloco o ngx-translate | Un servicio y un *pipe* con claves (`tickets.status.open`) | Cambia sin recargar | Librería nueva (decisión nueva, VD-044); claves en lugar de textos; sin comprobación al compilar; reescribir todas las pruebas |
| D. Diccionario propio | Un servicio de la aplicación con un mapa de textos | Sin dependencias | Reinventa plurales, variables y extracción |

### 2. Dónde se guarda el idioma elegido

| Opción | Cómo funciona | A favor | En contra |
|---|---|---|---|
| **1. En el navegador** | `localStorage`, como el tema; por defecto, el idioma del navegador | Sin cambios en el backend; está disponible antes de arrancar, que es cuando hace falta | No viaja entre dispositivos; el backend no lo conoce |
| 2. En la cuenta | Columna en `identity.users` (migración `V11`), devuelta por `/api/auth/me` y con un endpoint para cambiarla; además, una copia local para arrancar | Sigue a la persona en cualquier dispositivo; sirve para los correos | Más trabajo ahora; si la copia local no coincide, hay que recargar tras iniciar sesión; la primera necesidad real del backend llega en el Sprint 5 |

El idioma no es un dato de sesión ni un secreto, así que guardarlo en `localStorage` no contradice ADR-0005.

## Decisión propuesta

### 1. Alcance

- **Idiomas:** inglés y español. El código sigue en inglés y el inglés es el idioma de origen.
- **Se traducen:** textos visibles, etiquetas accesibles (`aria-label`), títulos de página, mensajes de validación y errores propios del frontend.
- **Formatos:** fechas, números y tiempo relativo según el idioma. `relativeTime` deja de fijar `'en'`. Además, se actualiza `<html lang>`.
- **No se traduce:**
  - el contenido de las personas (tickets, comentarios, documentos y nombres);
  - los datos de demostración;
  - el `detail` de los errores del backend. Donde hoy se muestra, el frontend usará un mensaje propio para cada caso conocido y el `detail` solo como último recurso.
- **El asistente del Sprint 4** responde en el idioma de la pregunta, aparte de esta decisión.

### 2. Mecanismo: opción B

- **Instalación:** `@angular/localize` con `--use-at-runtime`. Es el paquete oficial de Angular, de la misma versión que el resto del proyecto.
- **Marcado:** `i18n` en las plantillas y `$localize` en las constantes de TypeScript.
- **Archivo de traducción:** `ng extract-i18n --format=json` genera los mensajes en inglés, y la traducción vive en `src/locale/messages.es.json`. Se sirve como recurso estático y solo se descarga en español.
- **Arranque:** `main.ts` decide el idioma, carga sus traducciones y los datos de formato y fija `LOCALE_ID`. Solo después importa la aplicación y la arranca. Así, las constantes de TypeScript también salen traducidas.
- **Comprobación sin dependencias:** un *script* de `npm` compara los mensajes extraídos con el archivo en español y falla si falta alguno.
- **Variante de formato:** `es-CO` para fechas y números (lo indicó el responsable como país), con el texto en español neutro.

### 3. Preferencia: opción 1, en el navegador

- **Primera visita:** se usa el idioma del navegador (cualquier `es-*` da español; lo demás, inglés).
- **Selector:** en el menú de cuenta del shell y en la disposición de las páginas de acceso (inicio de sesión y aceptación de invitaciones). Cambiar de idioma guarda la elección y recarga.
- **Sprint 5:** cuando los correos necesiten el idioma, se decide con P-3 si pasa a la cuenta (opción 2) o a un idioma por organización. Lo hecho ahora no hay que deshacerlo: la copia local seguiría siendo necesaria para arrancar.

### 4. Planificación

- Una historia nueva, **`VD-S4-09` (P1, FE): interfaz en inglés y español**, que se hace antes de `VD-S4-08`, igual que `VD-S2-08` en el Sprint 2.
- Puede empezar mientras se espera la clave de Gemini.
- Su tamaño es parecido al de `VD-S2-08`: tocar todas las vistas sin cambiar su comportamiento.

## Consecuencias

- **Regla nueva en AGENTS.md §5:** todo texto nuevo de la interfaz se marca (`i18n` o `$localize`) y se traduce en la misma historia. Eso incluye el panel del asistente.
- **Pruebas:** las existentes siguen en inglés, el idioma de origen, y no hace falta reescribirlas. Se añaden pruebas de:
  - la elección del idioma y su valor por defecto;
  - los formatos en español;
  - que no falta ninguna traducción.
- **Recarga:** cambiar de idioma recarga la página. Si había un formulario con cambios, se pierde; se avisa como en el resto de la aplicación.
- **Backend:** sigue en inglés. Si un mensaje del servidor no tiene equivalente en el frontend, puede verse en inglés en una interfaz en español.
- **Coste de cada vista nueva:** traducirla añade un poco de trabajo.

## Pruebas exigidas al implementar

- `npm run build` y `npm test -- --watch=false` sin regresiones.
- La comprobación de traducciones falla si se quita una entrada del archivo en español.
- Recorrido real en los dos idiomas con las cuentas de demostración, incluidas fechas, recuentos y errores.
- Auditoría `web-design-guidelines`, con atención a textos más largos en español (botones, menús y tablas en móvil) y a `lang`.

## Respuestas del responsable (2026-12-23)

«Sí a todo lo recomendado»:

1. Inglés y español, solo la interfaz.
2. Mecanismo B: `@angular/localize` con las traducciones al arrancar y recarga al cambiar.
3. Preferencia en el navegador; la cuenta se decide con los correos del Sprint 5 (P-3).
4. Por defecto, el idioma del navegador, con formatos `es-CO`.
5. `VD-S4-09` antes de `VD-S4-08`, mientras se espera la clave de Gemini.

Las traducciones las escribe el equipo en el repositorio; no se usa ninguna API ni servicio de traducción.

## Notas de implementación (VD-S4-09, 2026-12-23)

- **Versión:** `@angular/localize` 22.3.0, la del resto de Angular; la 22.3.4 exige el compilador 22.3.4.
- **Arranque:** `main.ts` solo importa `i18n/language.ts`, que no usa `$localize`; la aplicación se importa después de cargar las traducciones (`bootstrap.ts`). Si `messages.es.json` no se puede cargar, la página arranca en inglés.
- **Archivos:** `src/locale/messages.json` lo genera `ng extract-i18n` (formato JSON, ids calculados) y se guarda en el repositorio; `messages.es.json` es la traducción, servida como `i18n/messages.es.json`. `npm run i18n:check` compara una extracción nueva con el archivo guardado y exige cada traducción con los mismos marcadores.
- **Mismo texto, distinto sentido:** un *meaning* (`meaning|descripción`) separa los mensajes que en español se traducen distinto (por ejemplo «Published» como estado y como filtro); una descripción sola no cambia el id.
- **Mensajes del backend:** `detailOf()` solo devuelve el detalle en inglés; en español la pantalla usa su propio mensaje. Los motivos fijos de fallo de indexación se traducen en el frontend; si aparece uno nuevo, se ve en inglés en la interfaz inglesa y como mensaje general en la española, hasta que se añada.
- **Fechas:** el patrón corto de `DatePipe` es un mensaje traducible (`MMM d, HH:mm` en inglés, `d MMM, HH:mm` en español); los nombres de mes los pone CLDR según `LOCALE_ID`.
- **Frases compuestas:** los textos con ternarios dentro de una frase se convirtieron en un mensaje completo por caso, y las listas de filtros usan `Intl.ListFormat`.
- **Tono:** español neutro con tuteo, como el «you» del inglés.

## Preguntas que se plantearon

1. **Alcance:** ¿inglés y español, solo la interfaz, sin traducir contenido ni mensajes del backend (recomendado)?
2. **Mecanismo:** ¿B, `@angular/localize` con recarga al cambiar (recomendado), A (una versión por idioma) o C (Transloco, sin recarga pero con una librería nueva)?
3. **Preferencia:** ¿en el navegador ahora y decidir la cuenta con los correos del Sprint 5 (recomendado), o en la cuenta ya, con la migración `V11`?
4. **Idioma y formatos por defecto:** ¿el del navegador con formatos `es-CO` (recomendado), o español siempre?
5. **Planificación:** ¿`VD-S4-09` antes de `VD-S4-08` y mientras se espera la clave de Gemini (recomendado), o al final del Sprint 4?
