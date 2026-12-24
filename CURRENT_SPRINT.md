# VernuDesk — Sprint actual

> **Sprint:** 5 — Email y métricas básicas
> **Estado:** EN CURSO (iniciado el 2026-12-23)
> **Última actualización:** 2026-12-23
> **Sprint anterior:** [Cierre del Sprint 4](docs/SPRINT_4_CIERRE.md) · [Cierre del Sprint 3](docs/SPRINT_3_CIERRE.md) · [Cierre del Sprint 2](docs/SPRINT_2_CIERRE.md) · [Cierre del Sprint 1](docs/SPRINT_1_CIERRE.md) · [Cierre del Sprint 0](docs/SPRINT_0_CIERRE.md)
> **Plan general:** [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md#sprint-5--email-y-métricas-básicas) · **Decisiones:** [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md)
> **Objetivo:** completar los canales acordados (tickets desde correo y notificaciones salientes) y cerrar el flujo funcional del MVP con un dashboard mínimo.

**Regla de seguimiento:** `Pendiente` → `En curso` → `En validación` → `Completado`. El estado solo cambia con evidencia (comandos y resultados reales).

## 1. Alcance y decisiones vigentes

- **Correo en el MVP (VD-003, AGENTS.md §2):** el correo entrante **solo crea tickets**; las notificaciones son salientes y las respuestas se hacen en el portal. No hay correo bidireccional ni se procesan respuestas de hilos como comentarios.
- **Proveedor de correo (P-3, abierto):** recepción por *webhook* y envío saliente, direcciones por organización y tratamiento de remitentes desconocidos. Lo decide el responsable con `VD-S5-01` (ADR nuevo). El proyecto se financia solo: se proponen primero opciones gratuitas o muy baratas, y el desarrollo local no debe depender de una cuenta de pago.
- **Asincronía (VD-028):** las notificaciones se emiten tras confirmar la operación, con persistencia, reintentos e idempotencia (Transactional Outbox o el registro de publicaciones de Spring Modulith). Sin RabbitMQ, Kafka ni un servicio *worker* aparte. La cola de indexación (ADR-0010) es el precedente de cola propia en PostgreSQL.
- **Módulo `communications`:** existe vacío y hoy solo puede depender de `organizations` y `tickets`. Si necesita `identity` (por ejemplo, buscar al cliente por su dirección con `EmailAddresses` o `AccountDirectory`), es una dependencia nueva de un módulo (P-14) y se acuerda antes.
- **Contexto RLS:** un *webhook* no trae sesión. Fijar el contexto de la organización a partir de la dirección receptora es un caso nuevo fuera de las excepciones de AGENTS.md §6 y **necesita un ADR**, igual que ADR-0007, ADR-0008 y ADR-0010.
- **Seguridad (AGENTS.md §8):** verificar la autenticidad del *webhook*, la pertenencia a la organización y la idempotencia; el correo es entrada no confiable (tipo, tamaño, adjuntos e inyección). Un remitente desconocido nunca obtiene acceso implícito.
- **Dashboard (VD-S5-07):** métricas de la organización activa, con `OrganizationAccess.require(…)`; sus consultas pueden vivir en `tickets` (no se crea un módulo de dashboards).
- **Fuera de alcance salvo aprobación (VD-039):** varias bandejas por organización, preferencias de notificación, plantillas versionadas, centro de notificaciones en la aplicación y resúmenes del diseño de datos v1.0.
- **Interfaz (VD-031, VD-044, VD-049):** cada vista nueva pasa por `ui-ux-pro-max`, las animaciones de Emil Kowalski y la auditoría `web-design-guidelines`, enseñando opciones clicables antes de construir; todo texto nuevo se traduce al español en la misma historia.

## 2. Backlog del Sprint 5

| Historia | Prioridad | Área | Resultado esperado | Depende de | Estado |
|---|---|---|---|---|---|
| `VD-S5-01` | P0 | DOC | Proveedor de correo con recepción por *webhook* y envío saliente; ADR y costes (resuelve P-3) | Decisión del responsable | Pendiente |
| `VD-S5-02` | P0 | BE | Dirección receptora asociada a la organización y autenticidad del *webhook* verificada | VD-S5-01 | Pendiente |
| `VD-S5-03` | P0 | BE | Ticket desde correo **solo** si el remitente es cliente autorizado de esa organización | VD-S5-02 | Pendiente |
| `VD-S5-04` | P0 | BE/BD | Sin duplicados: identificador estable del evento o mensaje e idempotencia | VD-S5-02 | Pendiente |
| `VD-S5-05` | P0 | BE | Notificaciones por creación, asignación y cambio de estado; reintentos sin doble envío intencional | VD-S5-01 | Pendiente |
| `VD-S5-06` | P0 | BE | Los correos indican que las respuestas se hacen en el portal; las respuestas de hilos no se procesan | VD-S5-05 | Pendiente |
| `VD-S5-07` | P0 | FE/BE | Métricas básicas por organización en Angular: abiertos, resueltos, cerrados y distribución por prioridad | — | Pendiente |
| `VD-S5-08` | P1 | BE | Pruebas de errores del proveedor y observabilidad de las entregas fallidas | VD-S5-05 | Pendiente |

## 3. Dependencias y bloqueos

| Bloqueo | Afecta | Situación |
|---|---|---|
| P-3 — proveedor de correo | VD-S5-01 a VD-S5-06 y VD-S5-08 | Abierto; lo decide el responsable con `VD-S5-01` |
| Contexto RLS para el *webhook* | VD-S5-02, VD-S5-03 | Necesita un ADR (caso nuevo fuera de AGENTS.md §6) |
| Dependencia `communications` → `identity` (P-14) | VD-S5-03 | Por acordar si hace falta buscar al remitente por su dirección |
| P-16 — auditoría | Tickets creados por correo, remitentes rechazados | Abierto; sin módulo `audit` |
| Datos de demostración con una sola organización | Criterios de bandejas y destinatario manipulado | Las pruebas automatizadas crean sus organizaciones; para la demo, segunda organización local (operador, ADR-0008) |

## 4. Criterios de aceptación del sprint

- [ ] Un mensaje válido dirigido a la bandeja de A crea **un solo ticket en A** aunque el *webhook* se repita.
- [ ] Un remitente no autorizado es rechazado o puesto en cuarentena según la política definida; nunca crea acceso implícito.
- [ ] La manipulación del campo de destinatario no permite crear tickets en otra organización.
- [ ] El cliente recibe una notificación y continúa la conversación en el portal.
- [ ] El dashboard muestra exclusivamente métricas de la organización activa.

**Demo:** enviar un correo de prueba, mostrar el ticket y la notificación, reprocesar el evento y demostrar que no se duplica.
**Riesgo a vigilar:** autenticidad del *webhook*, mapeo erróneo de bandejas y duplicados.

## 5. Definition of Done

- [ ] Cada historia cumple sus criterios y compila; las pruebas pertinentes pasan con comandos y resultados registrados abajo.
- [ ] Reglas de negocio con pruebas; acceso multiempresa y permisos con pruebas negativas (usuarios y organizaciones ajenos, destinatarios manipulados).
- [ ] Si hay persistencia nueva: migraciones Flyway versionadas (desde `V11`), probadas desde BD vacía; RLS probado con el rol de aplicación.
- [ ] `ApplicationModules.verify()` pasa; ningún módulo usa `*.internal.*` de otro.
- [ ] Las pruebas nunca llaman al proveedor de correo real ni a Gemini, ni necesitan claves.
- [ ] Si cambió Angular: `npm run build` y `npm test -- --watch=false` ejecutados con resultado real; `npm run i18n:check` completo.
- [ ] Contratos HTTP, errores y ADR documentados cuando cambian; sin secretos en el repositorio (claves del proveedor solo en `.env`, vacías en `.env.example`).

## 6. Registro

| Fecha | Trabajo | Verificación | Siguiente acción |
|---|---|---|---|
| 2026-12-23 | Sprint 4 cerrado ([SPRINT_4_CIERRE.md](docs/SPRINT_4_CIERRE.md)) con las nueve historias completadas. Sprint 5 iniciado con el backlog del plan | `cd backend && ./mvnw test`: 388 pruebas, 0 fallos. `cd frontend && npm test -- --watch=false`: 263 pruebas, 0 fallos; `npm run build` correcto | `VD-S5-01` |

## 7. Siguiente acción única

**`VD-S5-01`:** proponer al responsable el ADR del proveedor de correo (P-3), con opciones gratuitas o muy baratas para la recepción por *webhook* y el envío, cómo se verifica la autenticidad, cómo se prueba en local sin cuenta de pago y qué pasa con los remitentes desconocidos. Sin decidir por cuenta propia: el ADR queda propuesto hasta su aprobación.

Pendiente sin bloquear, que viene del Sprint 4 (previsto para el Sprint 6): demo del asistente con una segunda organización, límites reales de Gemini en AI Studio, calibración del umbral de distancia (0,40) y actualización de `README.md` y `docs/VERNUDESK_CONTEXT.md`.
