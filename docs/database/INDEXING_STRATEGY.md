# Estrategia de índices y rendimiento

## Principio

Diseñar índices según las consultas reales y medir antes de optimizar. No particionar ni crear índices especulativos de forma generalizada.

## Índices base

- PK UUID en entidades principales.
- `UNIQUE (organization_id, id)` donde se necesiten FKs compuestas.
- Índices tenant-first para consultas habituales: `(organization_id, status, created_at DESC)`.
- Índices sobre FKs utilizados en joins y borrados controlados.
- Índices únicos funcionales para slug/email normalizado cuando corresponda.

## Consultas prioritarias

| Dominio | Consulta | Índice candidato |
|---|---|---|
| Tickets | Cola por organización, estado y prioridad | `(organization_id, status_id, priority, updated_at DESC)` |
| Tickets | Tickets de un solicitante | `(organization_id, requester_customer_id, created_at DESC)` |
| Tickets | Código visible | `UNIQUE (organization_id, ticket_code)` |
| Asignaciones | Tickets por equipo/agente | `(organization_id, assigned_team_id, status_id)` |
| Comentarios | Historial cronológico | `(organization_id, ticket_id, created_at)` |
| Notificaciones | No leídas por usuario | Índice parcial por `read_at IS NULL` |
| Outbox | Eventos pendientes | Índice parcial por `published_at IS NULL, next_attempt_at` |
| Jobs RAG | Cola por estado/fecha | Índice parcial por estados pendientes |
| Auditoría | Búsqueda por tenant y fecha | `(organization_id, occurred_at DESC)` |
| IA | Consumo por usuario/período | `(organization_id, user_id, occurred_at)` |

Los índices candidatos deben validarse con `EXPLAIN (ANALYZE, BUFFERS)` sobre datos representativos.

## Búsqueda híbrida

- Texto: PostgreSQL Full Text Search con `tsvector` y GIN; idioma/configuración por documento.
- Vector: pgvector; elegir HNSW o IVFFlat según tamaño, latencia, memoria y patrón de filtros.
- Mantener metadatos de modelo, versión y dimensiones.
- Evitar mezclar embeddings incompatibles en la misma consulta.
- Probar filtros tenant/visibilidad junto con búsqueda vectorial para evitar fugas.

## Índices parciales y únicos

Usar índices parciales para colas activas, notificaciones no leídas, sesiones vigentes y trabajos pendientes cuando las consultas lo justifiquen.

## Particionamiento

No requerido inicialmente. Evaluar particionamiento por fecha para tablas de alto volumen (eventos, auditoría, usage, provider events) solo cuando el volumen, retención o mantenimiento lo justifique. El particionamiento afecta claves únicas, FK y RLS; requiere diseño explícito.

## Métricas

Monitorear latencia p50/p95/p99, filas examinadas, cache hit, locks, bloat, tamaño de índices, vacuum y consultas lentas.
