# VernuDesk — Sprint actual

> **Sprint:** 3 — Base de conocimientos por organización
> **Estado:** EN CURSO (iniciado el 2026-12-22)
> **Última actualización:** 2026-12-22
> **Sprint anterior:** [Cierre del Sprint 2](docs/SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](docs/SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-3--base-de-conocimientos-por-organización) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** artículos y PDF gestionados por organización y visibilidad, e indexados para la recuperación vectorial del Sprint 4.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Alcance de conocimiento (VD-015, confirmado por VD-039):** entidades `KnowledgeDocument` y `DocumentChunk`; visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL`; los fragmentos conservan la organización y su documento de origen. PostgreSQL con **pgvector** para los embeddings.
- **Fuera de este sprint (VD-039):** visibilidad `TEAM_RESTRICTED`, versiones, traducciones y colecciones del diseño de datos v1.0. Cada una necesitaría una aprobación expresa.
- **Permisos (matriz v1, ADR-0006):** `knowledge:manage` (propietario y administrador) crea, edita, publica y borra; `knowledge:read_internal` (personal) y `knowledge:read_shared` (todos, también clientes) para leer. Toda operación empieza con `OrganizationAccess.require(…)`.
- Tablas en un esquema `knowledge`, con `organization_id`, RLS (`ENABLE` y `FORCE`) y UUID v7 (VD-025 a VD-027).
- El módulo `knowledge` existe vacío y hoy solo puede depender de `organizations`. Guardar los PDF con `storage.ObjectStorage` (ADR-0009) exige añadir `storage` a sus dependencias y documentarlo.
- **Procesamiento asíncrono (VD-028):** la extracción y la indexación son trabajos persistentes, con reintentos e idempotencia, dentro del monolito; sin *brokers* ni servicios nuevos.
- PDF y artículos son entrada no confiable: tipo por contenido, tamaño, número de páginas y fallos controlados (AGENTS.md §8).
- **Interfaz (VD-044):** componentes propios con Angular Aria, CDK y Tailwind sobre los tokens; cada vista nueva con `ui-ux-pro-max`, animaciones de Emil Kowalski y auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir.

## 2. Backlog del Sprint 3

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S3-01` | P0 | BD, BE | `KnowledgeDocument` y `DocumentChunk` con organización, fuente, estado de indexación y visibilidad | Sprint 2 ✔; P-2 y P-15 para la columna vectorial | Pendiente |
| `VD-S3-02` | P0 | BE | CRUD mínimo de artículos y carga de PDF para quien tiene `knowledge:manage` | VD-S3-01 | Pendiente |
| `VD-S3-03` | P0 | BE | Visibilidad `SHARED_WITH_CUSTOMERS` e `INTERNAL` en lecturas y listados | VD-S3-02 | Pendiente |
| `VD-S3-04` | P0 | BE | Extracción de texto de PDF con controles de tipo, tamaño, páginas y fallos | VD-S3-02 | Pendiente |
| `VD-S3-05` | P0 | BD, BE, INFRA | Fragmentación e indexación en pgvector con metadatos de organización y visibilidad | VD-S3-04; P-2; P-15 | Pendiente |
| `VD-S3-06` | P0 | BE | Reindexar o reemplazar al modificar; borrar los fragmentos al eliminar o despublicar | VD-S3-05 | Pendiente |
| `VD-S3-07` | P1 | FE | Biblioteca en Angular con el estado de indexación | VD-S3-02 a VD-S3-04 | Pendiente |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-2 — proveedor de LLM y embeddings (servicio, modelo, dimensión, presupuesto, datos) | VD-S3-05 y la columna vectorial de VD-S3-01 | **Abierto.** Lo decide el responsable; propuesta con ADR antes de VD-S3-05 |
| P-15 — versión definitiva de PostgreSQL y pgvector | Imagen de Compose y Testcontainers (hoy `postgres:17.12` sin pgvector) | **Abierto**; va con P-2 |
| Dependencia `knowledge` → `storage` | VD-S3-02 (PDF) | Por documentar en `package-info.java` y en el registro al implementarla |
| P-16 — auditoría | Acciones sobre documentos | Abierto; sin módulo `audit` |

## 4. Criterios de aceptación del sprint

- [ ] Un cliente solo consulta artículos y PDF compartidos de su organización.
- [ ] Los fragmentos de A no aparecen en búsquedas autorizadas para B.
- [ ] Un documento actualizado o retirado no conserva fragmentos consultables obsoletos.
- [ ] Un PDF inválido o demasiado grande produce un error controlado sin comprometer el proceso.
- [ ] Cada resultado vectorial conserva la referencia al documento y al fragmento de origen.

**Demo:** cargar artículos y PDF en dos organizaciones, indexar y mostrar la recuperación filtrada.
**Riesgo a vigilar:** coste de embeddings, documentos hostiles y fragmentos desactualizados.

## 5. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos).
- [ ] Migraciones Flyway versionadas (desde `V8`), probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio.

## 6. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-22 | Sprint 2 cerrado ([SPRINT_2_CIERRE.md](docs/SPRINT_2_CIERRE.md)). Sprint 3 iniciado con el backlog del plan; P-2 y P-15 señalados como bloqueos de la indexación | Solo documentación | VD-S3-01 |

## 7. Siguiente acción única

**VD-S3-01:** modelar `KnowledgeDocument` y `DocumentChunk` (esquema `knowledge`, RLS, visibilidad y estado de indexación). La columna de embeddings depende de P-2 y P-15: proponer al responsable esas decisiones antes de crearla, o dejarla para VD-S3-05 si el modelo puede avanzar sin ella.
