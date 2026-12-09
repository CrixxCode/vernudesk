# Diseño general de base de datos — VernuDesk

## 1. Objetivo

Definir un modelo de datos para una plataforma SaaS de atención al cliente y soporte empresarial, multi-tenant, con tickets, equipos, clientes, base de conocimientos, asistente IA, comunicaciones, auditoría y gobierno de datos.

## 2. Stack y arquitectura

| Área | Decisión |
|---|---|
| Base de datos | PostgreSQL |
| Vectores | pgvector |
| Backend | Spring Boot |
| Modularidad | Monolito modular con Spring Modulith |
| Persistencia | Spring Data JPA / Hibernate como opción de implementación |
| Migraciones | Flyway |
| Pruebas | Testcontainers con PostgreSQL real |
| Multi-tenancy | Base compartida y esquemas por módulo |
| Seguridad | RBAC + PostgreSQL RLS |
| Eventos confiables | Transactional Outbox |
| Archivos | Object storage privado; PostgreSQL conserva metadatos |

Los esquemas PostgreSQL organizan límites de dominio. No representan microservicios ni obligan a desplegar módulos por separado.

## 3. Esquemas propuestos

| Esquema | Responsabilidad | Tablas candidatas |
|---|---|---:|
| `identity` | Usuarios, autenticación, sesiones y dispositivos | 8 |
| `authorization` | Roles, permisos y asignaciones globales | 4 |
| `organizations` | Tenants, membresías, equipos y clientes | 13 |
| `tickets` | Tickets, estados, comentarios e historial | 12 |
| `knowledge` | Documentos, versiones, RAG y feedback | 15 |
| `assistant` | Conversaciones, prompts, consumo y ejecuciones IA | 19 |
| `communications` | Bandejas, correo y notificaciones | 18 |
| `audit` | Auditoría transversal append-only | 1 |
| `governance` | Privacidad, retención, eliminación y exportación | 8 |
| `storage` | Registro común de objetos privados | 1 |
| **Total** | | **99** |

El total es un inventario preliminar. La normalización y el modelado detallado pueden consolidar, dividir o renombrar tablas.

## 4. Principios del modelo

1. Identidad global: `identity.users` no se duplica por organización.
2. Membresía organizacional: el acceso de una persona a un tenant se expresa mediante `organizations.organization_memberships`.
3. Roles: los roles de plataforma y organización son ámbitos distintos; los roles organizacionales del MVP son predefinidos y no personalizables.
4. Tenant isolation: toda entidad propiedad de una organización lleva `organization_id`, salvo catálogos globales o entidades globales.
5. Integridad: las claves foráneas compuestas deben impedir relaciones entre recursos de tenants distintos.
6. Auditoría: los historiales específicos de dominio conservan hechos funcionales; `audit.audit_events` conserva trazabilidad transversal sin duplicar indiscriminadamente cada detalle.
7. Archivos: los binarios se guardan en almacenamiento privado externo; `storage.stored_objects` conserva metadatos.
8. IA: la IA propone y redacta; las acciones que modifican negocio requieren aprobación humana.
9. Asincronía: Outbox, trabajos persistentes, reintentos e idempotencia.
10. Evolución: diseñar la visión completa, pero implementar por capacidades y sprints.

## 5. Identificadores y timestamps

- UUID v7 para entidades principales.
- La generación de UUID v7 puede realizarse en aplicación o en PostgreSQL si la versión objetivo soporta una función nativa compatible. No asumir disponibilidad sin fijar la versión exacta.
- Claves compuestas en tablas de relación y restricciones tenant-scoped.
- `TIMESTAMPTZ` almacenado en UTC; la zona horaria de visualización pertenece a usuario/organización.
- `created_at`, `updated_at` y `deleted_at` solo donde tengan semántica clara.
- `version` o `@Version` para bloqueo optimista en entidades editables.

## 6. Modelo multi-tenant

Base compartida, esquemas por módulo y filas compartidas entre organizaciones. El aislamiento se implementa con:
- validación de membresía y permisos en el backend;
- `organization_id` en entidades tenant-scoped;
- RLS en PostgreSQL;
- claves únicas y foráneas compuestas;
- pruebas automatizadas de aislamiento.

RLS no sustituye RBAC ni las reglas de visibilidad de negocio.

## 7. Prioridades de implementación

### MVP Core
- Fundación PostgreSQL, extensiones, esquemas, Flyway y RLS.
- Identidad email/contraseña, sesiones y roles.
- Organización, propietario, invitaciones, membresías y equipos.
- Tickets, catálogo de estados, prioridad, categorías, asignación, comentarios e historial.
- Artículos y PDF, versiones, procesamiento RAG inicial y búsqueda híbrida.
- Asistente cliente/agente con proveedor inicial, persistencia, citas, consumo y aprobación humana.
- Portal web, correo entrante, notificaciones email/in-app y Outbox.
- Auditoría esencial, storage privado y pruebas.

### Ampliaciones incrementales
- 2FA, dominios personalizados, personalización ampliada, flujos avanzados de privacidad/exportación, múltiples proveedores y canales adicionales.
- Mejoras de RAG, métricas, políticas avanzadas y automatizaciones.

### Futuro
- SSO, proveedores/canales adicionales y asistentes especializados.
- Roles organizacionales personalizables y estados de ticket personalizados cuando se prioricen.
- Integraciones externas de conocimiento y dominios personalizados.

La clasificación exacta por sprint se determina en `IMPLEMENTATION_PLAN.md`.

## 8. Riesgos y decisiones pendientes antes del DDL

- Fijar versión mínima de PostgreSQL y versión de pgvector.
- Fijar dimensiones/modelos de embeddings y estrategia de re-embedding.
- Definir matriz exacta de permisos por rol.
- Confirmar catálogo inicial de estados de ticket.
- Definir política de borrado/anónimo para usuarios compartidos entre tenants.
- Definir proveedor de object storage y gestor de secretos.
- Definir estrategia de particionamiento solo con métricas de volumen.
- Validar retención legal y contractual por jurisdicción.
