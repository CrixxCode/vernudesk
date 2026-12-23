# VernuDesk — Sprint actual

> **Sprint:** 4 — Asistentes IA con RAG autorizado
> **Estado:** EN CURSO (iniciado el 2026-12-23)
> **Última actualización:** 2026-12-23
> **Sprint anterior:** [Cierre del Sprint 3](docs/SPRINT_3_CIERRE.md) · [Cierre del Sprint 2](docs/SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](docs/SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-4--asistentes-ia-con-rag-autorizado) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** responder preguntas con el conocimiento que cada usuario puede leer, citando las fuentes y sin acciones autónomas.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Proveedor (VD-047, [ADR-0011](docs/adr/0011-embeddings-modelos-de-ia-y-pgvector.md)):** solo niveles gratuitos de Google Gemini, sin cuenta de facturación y con datos de demostración. Los embeddings `gemini-embedding-001` (768) ya están implementados en `knowledge`. El chat usará un modelo Gemini Flash gratuito, con la misma `GEMINI_API_KEY`. Pasar a un modelo de pago exige una decisión nueva del responsable.
- **Qué queda de `VD-S4-01`:** el proveedor ya está elegido. Falta fijar el modelo Flash concreto según lo que ofrezca entonces el nivel gratuito, los límites de consumo por organización y qué se registra de cada pregunta. Se documenta como nota de ADR-0011 o, si cambia algo de lo decidido, con una decisión nueva.
- **Módulo `assistant`:** existe vacío y puede depender de `organizations` y `knowledge`. Usará la búsqueda de fragmentos mediante un contrato público de `knowledge` (`VD-S4-02`). Hoy `ChunkSearch` es interno, sin HTTP, y solo devuelve fragmentos de documentos publicados y visibles. Ese contrato también calculará el vector de la pregunta.
- **Permisos (matriz v1, ADR-0006):** `assistant:use` lo tienen los cuatro roles. La recuperación aplica además `knowledge:read_internal` o `knowledge:read_shared`: el cliente solo recupera documentos `SHARED_WITH_CUSTOMERS` y el personal también los `INTERNAL`. Toda pregunta empieza con `OrganizationAccess.require(…)`.
- **Contexto del servidor (AGENTS.md §8):** organización, identidad y rol se resuelven en el backend. El filtro por organización, visibilidad y publicación se aplica **antes** de construir el contexto del modelo. Nunca se confía en lo que envíe el navegador.
- **Conversaciones (VD-039):** el MVP no exige guardar conversaciones completas. Persistirlas, versionar los *prompts* o guardar trazas del diseño de datos v1.0 necesita una aprobación expresa.
- **Sin acciones:** la IA no cierra, asigna ni cambia tickets, ni ejecuta operaciones de negocio. Solo responde.
- **Entrada no confiable:** el texto de los PDF y artículos recuperados puede intentar inyectar instrucciones o pedir datos. Va delimitado como contexto, nunca como instrucciones, y las citas solo pueden apuntar a fragmentos realmente recuperados.
- **Idiomas (VD-049, [ADR-0012](docs/adr/0012-idiomas-de-la-interfaz.md)):** interfaz en inglés y español con `@angular/localize`; todo texto nuevo, incluido el panel del asistente, se marca y se traduce en la misma historia.
- **Interfaz (VD-031, VD-044):** el asistente es el panel lateral bajo demanda del shell. Cada vista nueva pasa por `ui-ux-pro-max`, las animaciones de Emil Kowalski y la auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir.

## 2. Backlog del Sprint 4

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S4-01` | P0 | DOC | Modelo de chat Flash gratuito, límites de consumo y datos registrados | VD-047 ✔ (proveedor); comprobación real de Gemini | Pendiente |
| `VD-S4-02` | P0 | BE | Spring AI dentro de `assistant` mediante contratos públicos de `knowledge` y `organizations` | VD-S4-01 | Pendiente |
| `VD-S4-03` | P0 | BE | Contexto (organización, identidad y rol) resuelto en el servidor antes de recuperar | VD-S4-02 | Pendiente |
| `VD-S4-04` | P0 | BE | Respuestas a clientes solo con documentos `SHARED_WITH_CUSTOMERS` de su organización | VD-S4-03 | Pendiente |
| `VD-S4-05` | P0 | BE | Respuestas al personal con documentos compartidos e internos de su organización | VD-S4-03 | Pendiente |
| `VD-S4-06` | P0 | BE | Referencias verificables y aviso de falta de evidencia cuando el contexto no basta | VD-S4-04, VD-S4-05 | Pendiente |
| `VD-S4-07` | P0 | BE | Pruebas de fuga entre organizaciones, acceso interno e inyección de instrucciones en PDF | VD-S4-04 a VD-S4-06 | Pendiente |
| `VD-S4-09` | P1 | FE | Interfaz en inglés y español: textos marcados y traducidos, selector de idioma y formatos por idioma (VD-049, [ADR-0012](docs/adr/0012-idiomas-de-la-interfaz.md)); antes de `VD-S4-08` | VD-049 ✔ | En curso |
| `VD-S4-08` | P1 | FE | Panel del asistente en Angular para clientes y personal; métricas de coste y latencia sin contenido sensible | VD-S4-06 | Pendiente |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| Comprobación real de los embeddings (pasa del Sprint 3) | VD-S4-01 en adelante | **Abierto.** El responsable crea `GEMINI_API_KEY` en Google AI Studio, en un proyecto sin facturación, y la escribe en `.env`; después se comprueba que la demo pasa a `INDEXED` con un vector de 768 por fragmento |
| Límites del nivel gratuito de Gemini | VD-S4-01, VD-S4-08 | Por medir con la clave real; el nivel gratuito puede cambiar (VD-047) |
| P-16 — auditoría | Preguntas al asistente y acciones sobre documentos | Abierto; sin módulo `audit` |
| Datos de demostración con una sola organización | Demo «consulta desde otra empresa sin fuga» | Crear una segunda organización con el operador (ADR-0008) o ampliar `dev-seed`, solo en local |

## 4. Criterios de aceptación del sprint

- [ ] La pregunta de un cliente no recupera documentos internos de su organización.
- [ ] Ningún rol recupera documentos de otra organización.
- [ ] Las citas corresponden a fragmentos realmente recuperados y autorizados.
- [ ] Sin contexto suficiente, el asistente no inventa una resolución.
- [ ] La IA no cierra ni asigna tickets ni ejecuta operaciones de negocio.

**Demo:** la misma pregunta con una cuenta de cliente y otra de agente, con fuentes distintas; y una pregunta desde otra organización, sin fuga.
**Riesgo a vigilar:** recuperación insegura, alucinaciones y límites del nivel gratuito.

## 5. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos).
- [ ] Si hay persistencia nueva: migraciones Flyway versionadas (desde `V11`), probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Las pruebas nunca llaman a Gemini ni necesitan clave (modelos deterministas, como `FakeEmbeddingModel`).
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio.

## 6. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-23 | Sprint 3 cerrado ([SPRINT_3_CIERRE.md](docs/SPRINT_3_CIERRE.md)) sin la comprobación real de Gemini, que pasa a este sprint. Sprint 4 iniciado con el backlog del plan; el proveedor de `VD-S4-01` ya está decidido por VD-047 | Solo documentación | Comprobar los embeddings con una clave real |
| 2026-12-23 | Propuesta de [ADR-0012](docs/adr/0012-idiomas-de-la-interfaz.md), interfaz en inglés y español (sería VD-049 y la historia `VD-S4-09`), a petición del responsable; sin implementar | Solo documentación; documentación oficial de Angular 22.3.4 consultada | Respuestas del responsable a ADR-0012 |
| 2026-12-23 | ADR-0012 aceptado con todas las opciones recomendadas (VD-049); historia `VD-S4-09` añadida al Sprint 4 antes de `VD-S4-08` | Solo documentación | VD-S4-09 |

## 7. Siguiente acción única

**Comprobar los embeddings con una clave real y después proponer `VD-S4-01`:**

1. El responsable crea `GEMINI_API_KEY` en Google AI Studio, en un proyecto **sin facturación**, y la escribe en `.env`.
2. Se reinicia el backend importando las variables.
3. El artículo «Restablecer la contraseña» de la demo debe pasar a `INDEXED`, con un vector de 768 por fragmento.
4. Con eso medido, se propone el modelo Flash gratuito, los límites de consumo y los datos que se registran.
