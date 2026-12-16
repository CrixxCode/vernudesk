# VernuDesk — Brand guidelines

**Versión 0.1.0 · Estado: propuesta de trabajo, pendiente de aprobación final.**

## Estrategia
VernuDesk es una plataforma SaaS B2B multiempresa de soporte y gestión de solicitudes, con tickets, conocimiento e IA basada en documentación autorizada. Mercado horizontal e internacional. Proyecto de portafolio con potencial comercial. La IA es un diferenciador, no la identidad central.

- Dirección creativa: Intelligent Premium.
- Filosofía: Quiet Intelligence (inteligencia discreta).
- Propósito: hacer el soporte empresarial más inteligente y sencillo.
- Misión: conectar personas, solicitudes y conocimiento en una experiencia unificada.
- Visión: transformar el soporte mediante tecnología intuitiva e inteligente.
- Valores: claridad, confianza, eficiencia, simplicidad.
- Personalidad: minimalista, premium, tecnológica, profesional y humana.
- Promesa: menos complejidad, mejores respuestas.
- Eslogan EN: **Support, made smarter.**
- Eslogan ES: **Soporte más inteligente.**
- Nombre escrito: VernuDesk. No Vernudesk, Vernu Desk o VERNUDESK salvo necesidad técnica.
- El nombre sigue siendo provisional; revisar antecedentes marcarios antes de comercializar.

## Logotipo: Vertex — Axis
Dos formas geométricas convergen en una V, metáfora de la solicitud y su resolución. La geometría plana es una reconstrucción vectorial propuesta de los bocetos, no una vectorización exacta. El logotipo se compone de isotipo y wordmark; este último se ha trazado a partir de Inter Display SemiBold (Geist no estaba disponible en el entorno de generación). Los archivos SVG tienen contornos y no dependen de fuentes instaladas. El producto conserva Geist como familia propuesta; evaluar la coherencia antes de aprobar el wordmark.

- `logo-light.svg`: fondos claros; `logo-dark.svg`: fondos oscuros.
- `logo-mono-black.svg`, `logo-mono-white.svg`: fondos contrastantes, impresión o limitaciones de color.
- `symbol-*.svg`: navegación compacta, avatar y espacios reducidos.
- `app-icon.svg`: marca blanca sobre violeta; `favicon.svg` y `favicon.ico`: pestaña del navegador.
- PNG para exportaciones; los SVG son la fuente maestra.
- Área de seguridad: 1/4 de la altura visible del símbolo, en todos los lados; reservar externamente al SVG.
- Tamaños recomendados inicialmente: logo horizontal ≥ 120 px de ancho; isotipo ≥ 24 px de ancho; favicon dedicado a 16/32/48 px. Validar legibilidad en dispositivos reales.
- No rotar, deformar, recolorear arbitrariamente, añadir sombras ni incorporar el eslogan al archivo maestro.

## Sistema cromático
| Color | HEX | Uso |
|---|---|---|
| Vernu Violet | #6D5CE7 | Marca, acción principal y acento claro |
| Deep Indigo | #4338CA | Énfasis en claro |
| Soft Violet | #A99AFB | Acento en oscuro y segundo plano del símbolo |
| Vernu Black | #0C0D12 | Fondo oscuro y texto de marca sobre claro |
| Graphite | #181A23 | Superficies elevadas oscuras |
| Cloud | #F8F9FC | Fondo claro |
| White | #FFFFFF | Superficies claras y wordmark sobre oscuro |

Los tokens de tema son la fuente de implementación: `frontend/src/styles/brand-tokens.css`. `brand-tokens.json` contiene sus valores para referencia e intercambio. No usar colores hexadecimales directamente en componentes salvo activos gráficos o excepciones documentadas. Fondo de acción y acento de texto son roles diferentes; no sustituirlos entre sí. Bordes decorativos no equivalen a límites de controles. Ver `BRAND_CONTRAST.md` para los pares comprobados. No comunicar estado únicamente por color.

## Tipografía
- Geist Sans (`Geist`): interfaz y comunicación; fallback Inter, system-ui, sans-serif. En el frontend se carga la versión variable con el paquete `@fontsource-variable/geist` (licencia OFL), de ahí el nombre `Geist Variable` en `--vd-font-sans`.
- Geist Mono: IDs, código y datos técnicos; fallback ui-monospace, monospace.
- Escala: Display 56/600, H1 32/600, H2 24/600, H3 18/600, body 14–16/400, label 13/500, caption 12/400. Usar interlineado de 1.5 para textos corridos.
- Las fuentes no se incluyen; integrarlas desde su distribución oficial y revisar licencia. Mantener fallbacks hasta su integración.

## UI y comportamiento
- Base 4 px; espaciados 4, 8, 12, 16, 20, 24, 32, 48 px. Radios 6 px controles, 8 px tarjetas, 12 px modales.
- Lucide como propuesta de iconografía; contorno 1.5–2 px. Añadir nombres accesibles a botones de solo icono.
- Usar bordes finos, superficies neutras, sombras discretas, y movimiento de 120–180 ms respetando `prefers-reduced-motion`.
- Claro, oscuro y sistema tienen igual prioridad. Foco de teclado visible y navegación sin ratón. No ocultar información esencial tras hover.
- Tickets: Nuevo / New (info), En proceso / In progress (warning), Resuelto / Resolved (success), Cerrado / Closed (neutral). Prioridad Baja / Low (neutral), Media / Medium (warning), Alta / High (danger). Mostrar texto junto al color y, cuando aporte valor, icono.
- IA: identificar sus respuestas como asistencia; mostrar fuentes y comunicar ausencia de evidencia. No sugerir acciones autónomas fuera del alcance del MVP.
- Textos breves y directos. Ejemplo: «No encontramos información suficiente en tu base de conocimientos». EN: «We couldn't find enough information in your knowledge base.»
- Referencias estéticas: Linear y Vercel, sin copiar sus marcas ni interfaces.

## Integración Angular
1. Los activos de marca están en `frontend/public/brand/`. `angular.json` copia el contenido de `frontend/public/` a la raíz de salida; en el navegador se sirven bajo `/brand/`.
2. Importar tokens desde el stylesheet global, por ejemplo `@import './styles/brand-tokens.css';` si el global está en `src/styles.css` o `src/styles.scss`. No reemplazar los estilos existentes sin revisarlos.
3. Aplicar `data-theme="light"` o `data-theme="dark"` al elemento `html`; eliminar ese atributo para seguir la preferencia del sistema. Persistir elección localmente en el futuro servicio de tema; si hay SSR, proteger acceso al navegador.
4. Configurar favicon en `index.html` con `/brand/favicon.svg`. Usar logo adecuado al tema y `alt="VernuDesk"` donde sea informativo.
5. Usar tokens semánticos en componentes y comprobar estados hover, focus-visible, disabled, error, loading y empty. Diseñar primero shell, login y tickets; después conocimiento y asistente. No ampliar funcionalidades del MVP por razones estéticas.
6. Si se modifican valores, sincronizar JSON/CSS, actualizar este documento y repetir las pruebas de contraste y regresión visual.

```css
:root { font-family: var(--vd-font-sans); }
body { background: var(--vd-bg); color: var(--vd-text); }
.button-primary { background: var(--vd-action); color: var(--vd-on-action); border-radius: var(--vd-radius-button); }
.button-primary:hover { background: var(--vd-action-hover); }
:focus-visible { outline: 2px solid var(--vd-focus); outline-offset: 3px; }
```

## Pendientes de aprobación
- Aprobar o refinar Axis y su wordmark; validar reconocimiento y semejanzas con otras marcas.
- Confirmar disponibilidad comercial del nombre y símbolo antes de invertir en registro o lanzamiento.
- Incorporar las fuentes definitivas, validar tamaños reales, contraste de todos los componentes y accesibilidad integral.
- Implementar y probar el tema en el frontend real: estos recursos no modifican ni prueban el repositorio Angular.
