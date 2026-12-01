# VernuDesk — Registro de decisiones técnicas y de arquitectura

> **Versión del documento:** 0.2  
> **Fecha de corte:** 30 de noviembre de 2026  
> **Estado del proyecto:** planificación completada para iniciar el Hito 0; no se presupone código implementado  
> **Documento complementario:** [`VERNUDESK_CONTEXT.md`](./VERNUDESK_CONTEXT.md)  
> **Nombre de trabajo:** **VernuDesk** (provisional; no validado como marca)
> **Ubicación:** `docs/VERNUDESK_DECISIONES_TECNICAS.md`. Las rutas `docs/...` citadas sin enlace se interpretan desde la raíz del repositorio.  
> **Cambio de arquitectura del 30-11-2026:** la decisión **VD-014** adopta **Angular + TypeScript** y sustituye React. Véase [`adr/0001-adopcion-angular.md`](./adr/0001-adopcion-angular.md).

## 0. Propósito y reglas de interpretación

Este documento registra las decisiones tomadas durante la definición de VernuDesk, sus motivos y sus consecuencias. Está pensado para que un agente de IA, un desarrollador o un futuro colaborador entienda **por qué** se eligió una solución, y no solo **qué** herramientas se nombraron.

### Convención de estados

- **CONFIRMADA:** decisión seleccionada explícitamente por el responsable del proyecto o acordada como requisito funcional del MVP.
- **BASE DE DISEÑO:** decisión arquitectónica que forma parte de la propuesta adoptada y debe respetarse durante el arranque, aunque algunos detalles de implementación puedan refinarse.
- **RECOMENDADA:** propuesta razonada, **todavía no ratificada** como decisión inmutable. Puede ajustarse con un ADR.
- **PENDIENTE:** todavía no se ha escogido una solución.

**Regla para el agente:** no convertir una recomendación en requisito definitivo sin indicarlo. No agregar funcionalidades fuera del MVP, no asumir que un archivo existe solo porque aparece en esta documentación y registrar cualquier cambio relevante en un ADR. Cuando la implementación contradiga este documento, explicar la discrepancia antes de reestructurar el código.

---

## 1. Resumen ejecutivo de decisiones

| ID | Decisión | Estado |
|---|---|---|
| VD-001 | Proyecto de aprendizaje y portafolio; SaaS horizontal de soporte | CONFIRMADA |
| VD-002 | `VernuDesk` como nombre provisional de trabajo | CONFIRMADA |
| VD-003 | MVP con portal, tickets, email de entrada/notificaciones, artículos/PDF y RAG | CONFIRMADA |
| VD-004 | Backend con Spring Boot y Java | CONFIRMADA |
| VD-005 | Monolito modular: un backend y un despliegue | CONFIRMADA |
| VD-006 | Spring Modulith y organización de paquetes por funcionalidad | BASE DE DISEÑO |
| VD-007 | Seis módulos de negocio con contratos públicos | BASE DE DISEÑO |
| VD-008 | Contratos públicos y eventos internos para comunicar módulos | BASE DE DISEÑO |
| VD-009 | Multiempresa en PostgreSQL compartido con aislamiento por organización | BASE DE DISEÑO |
| VD-010 | Identidad global y RBAC por membresía (admin, agente, cliente) | CONFIRMADA |
| VD-011 | Clientes por invitación, sin autorregistro público | CONFIRMADA |
| VD-012 | Gestión de tickets: estados, prioridades, comentarios y adjuntos | CONFIRMADA |
| VD-013 | Email entrante crea tickets; respuesta en portal; notificaciones salientes | CONFIRMADA |
| VD-014 | Angular + TypeScript como frontend, en reemplazo de React | CONFIRMADA |
| VD-015 | PostgreSQL + pgvector para datos relacionales y vectores | BASE DE DISEÑO |
| VD-016 | RAG para agentes y clientes con controles de visibilidad | CONFIRMADA / BASE DE DISEÑO |
| VD-017 | Spring Security y autorización siempre en backend | BASE DE DISEÑO |
| VD-018 | Sesiones HTTP con cookie y CSRF en vez de JWT propio | RECOMENDADA |
| VD-019 | Maven, Flyway, JPA, Docker Compose, Testcontainers | RECOMENDADA |
| VD-020 | Entregas incrementales: Hitos 0 a 5 y pruebas desde el inicio | BASE DE DISEÑO |

---

## 2. Decisiones de producto que condicionan la arquitectura

### VD-001 — Finalidad, mercado y estrategia

**Estado:** CONFIRMADA

**Decisión:** VernuDesk es un SaaS B2B **horizontal** para gestionar solicitudes de soporte de distintas organizaciones. Su objetivo principal en la primera etapa es **aprendizaje y portafolio**, con la posibilidad de evolucionar hacia un producto comercial en el futuro.

**Motivos:** aprender arquitectura empresarial, Spring, seguridad multiempresa, integraciones y RAG mediante un producto realista.

**Consecuencias:** no desarrollar lógica especializada para hoteles, universidades, agencias ni otras industrias; la calidad de ingeniería es prioritaria sobre funciones comerciales accesorias.

### VD-002 — Nombre de trabajo

**Estado:** CONFIRMADA

**Decisión:** usar **VernuDesk** en código, documentación y prototipos internos del MVP. El nombre **no tiene aprobación marcaria definitiva**.

**Consecuencias:** la identidad visual debe ser fácil de sustituir; evitar compromisos comerciales, registros o gastos significativos asociados a la marca antes de una verificación formal.

### VD-003 — Alcance funcional cerrado del MVP

**Estado:** CONFIRMADA

**Incluye:**

1. Organizaciones independientes dentro de la plataforma.
2. Usuarios globales, membresías, roles e invitaciones a clientes.
3. Portal para clientes y panel para agentes/administradores.
4. Tickets con estado, prioridad, asignación manual, comentarios públicos/internos y adjuntos.
5. Creación de tickets por email y notificaciones por correo; las respuestas se realizan en el portal.
6. Base de conocimientos por organización con artículos y PDF.
7. Asistente RAG para **clientes y agentes**, con acceso diferenciado a documentación.
8. Indicadores básicos de tickets.

**Fuera del MVP:** SLA configurables, roles personalizados, automatizaciones avanzadas, WhatsApp, correo bidireccional con seguimiento de hilos, facturación, suscripciones, microservicios, Kubernetes y agentes IA con acciones autónomas.

**Consecuencia:** las decisiones técnicas deben servir estas capacidades, no justificar la incorporación de otras.

---

## 3. Decisiones de arquitectura general

### VD-004 — Backend Spring Boot y Java

**Estado:** CONFIRMADA

**Decisión:** implementar el backend en **Java con Spring Boot**, en lugar de ASP.NET Core o NestJS.

**Motivos:** ampliar experiencia fuera de .NET, aprender el ecosistema Spring y fortalecer conocimientos de modularidad, transacciones, persistencia y seguridad.

**Consecuencias:** habrá curva de aprendizaje, por lo que los primeros hitos deben ser pequeños y verificables. No introducir un segundo backend Python para el RAG inicial.

**Objetivos de versión conversados:** Java 21 LTS, Spring Boot 4.2.0, Spring Modulith 2.2.x, Spring AI 2.1.0. **Antes de fijar versiones en el proyecto, verificar compatibilidad, BOM, coordenadas y compilación con fuentes oficiales.** Son objetivos iniciales, no evidencia de que el entorno ya esté instalado.

### VD-005 — Monolito modular

**Estado:** CONFIRMADA

**Decisión:** una **única aplicación backend desplegable** organizada en módulos de dominio; no una colección de microservicios.

**Motivos:** aprendizaje de límites del dominio con complejidad operativa controlada; desarrollo viable durante vacaciones.

**Consecuencias:** un solo proceso Spring Boot, un despliegue de backend y una base de datos principal; el escalado inicial es de la aplicación completa. No se requiere red interna HTTP entre módulos ni un contenedor por módulo.

### VD-006 — Spring Modulith y package-by-feature

**Estado:** BASE DE DISEÑO

**Decisión:** emplear Spring Modulith para observar/verificar límites, con paquetes organizados por dominio (`identity`, `organizations`, etc.).

**Reglas:**

- Los módulos exponen contratos Java en su API pública.
- Implementaciones, entidades JPA y repositorios permanecen dentro de `internal` cuando sea aplicable.
- Está prohibido que un módulo importe las clases de `otro_modulo.internal.*`.
- Añadir una prueba con `ApplicationModules.of(VernuDeskApplication.class).verify()` o equivalente acorde a la versión efectiva.
- Evitar ciclos de dependencias.

**Consecuencia:** los tests de arquitectura forman parte del Hito 0, no son un refinamiento posterior.

### VD-007 — Seis módulos y responsabilidades

**Estado:** BASE DE DISEÑO

| Módulo | Responsabilidad | API pública esperada |
|---|---|---|
| `identity` | Identidades globales y credenciales | Consulta mínima de identidad/autenticación |
| `organizations` | Organizaciones, membresías, roles e invitaciones | Verificar pertenencia y permisos en una organización |
| `tickets` | Ciclo de vida de tickets, comentarios, adjuntos, indicadores | Casos de uso autorizados y eventos de ticket |
| `knowledge` | Artículos, PDF, indexación, visibilidad y fragmentos | Búsqueda documental autorizada |
| `assistant` | Orquestación RAG, respuestas y citas | Consultar asistente para cliente/agente |
| `communications` | Email entrante y notificaciones | Adaptadores de recepción y consumidores de eventos |

**Dependencias dirigidas propuestas:**

```text
organizations  -> identity
tickets        -> organizations
knowledge      -> organizations
assistant      -> organizations, knowledge
communications -> organizations, tickets
```

Las flechas indican consumo de la API pública del módulo destino. Deben permanecer **acíclicas**. No crear por defecto un módulo separado para dashboards: sus consultas básicas pueden vivir en `tickets`.

### VD-008 — Comunicación directa y por eventos

**Estado:** BASE DE DISEÑO

**Decisión:** contratos públicos para consultas o validaciones inmediatas; eventos internos para efectos secundarios como notificaciones después de crear tickets.

**Ejemplo:** `tickets` guarda un ticket y publica `TicketCreated`; `communications` procesa la notificación sin que `tickets` dependa del proveedor de correo.

**Recomendaciones de implementación:** eventos después de confirmar la operación, consumo idempotente, persistencia/reintentos para envíos críticos mediante mecanismos de Spring Modulith u outbox. No añadir RabbitMQ, Kafka ni un servicio worker independiente al arrancar.

### VD-014 — Frontend Angular + TypeScript (sustituye React)

**Estado:** CONFIRMADA · Actualizada el 30-11-2026

**Decisión:** desarrollar **una aplicación web Angular con TypeScript**, separada del backend Spring Boot, que ofrecerá el portal de clientes y el panel de agentes/administradores mediante una API HTTP/REST. React deja de ser parte del stack definido.

**Motivos:** preferencia expresa del responsable del proyecto; aprendizaje y experiencia práctica con Angular, manteniendo un frontend estructurado por funcionalidades.

**Consecuencias:** no modifica los seis módulos del monolito, el modelo multiempresa, el alcance del MVP ni los contratos del backend. El frontend **no** es autoridad sobre permisos: el backend debe verificar siempre identidad, membresía, rol y acceso al recurso.

**Convenciones recomendadas (no confirmadas como requisitos definitivos):** componentes *standalone*, Angular Router con carga diferida por áreas cuando aporte valor, `HttpClient` con tipos definidos, formularios reactivos y separación por funcionalidades (`auth`, `organizations`, `tickets`, `knowledge`, `assistant`, `shared`). Evitar añadir una librería global de estado por defecto.

**Pendiente:** elegir versión concreta de Angular y Node según compatibilidad oficial al iniciar `frontend/`, decidir biblioteca de interfaz (o ninguna) y ratificar estrategia de sesiones/cookies/CSRF, considerando la topología de frontend y API.

**Evidencia de decisión:** [`adr/0001-adopcion-angular.md`](./adr/0001-adopcion-angular.md). La aplicación base Angular se creó y verificó el 2026-12-01 por petición expresa; véanse [`adr/0002-inicializacion-de-aplicaciones.md`](./adr/0002-inicializacion-de-aplicaciones.md) y `CURRENT_SPRINT.md`. Las pantallas de VD-S1-07 siguen pendientes.

---

## 4. Identidad, organizaciones y seguridad

### VD-009 — Multiempresa de base de datos compartida

**Estado:** BASE DE DISEÑO

**Decisión:** una **base de datos PostgreSQL compartida**, con esquema lógico compartido, y un `organization_id` para los recursos empresariales.

**Motivos:** reducir costes y complejidad sin sacrificar el ejercicio de aislamiento multi-tenant.

**Invariantes obligatorias:**

- Autenticar antes de autorizar operaciones empresariales.
- Resolver y validar una membresía activa dentro de la organización solicitada.
- Filtrar recursos por `organization_id` desde la consulta, no confiar en el ID enviado por la UI.
- Comprobar permisos de recurso además del rol general.
- Usar restricciones relacionales e índices/foreign keys compuestos donde ayuden a reforzar relaciones dentro de una misma organización.
- Mantener pruebas de acceso cruzado **entre organizaciones**.

**Pendiente:** diseño físico exacto, restricciones específicas y si más adelante se incorpora PostgreSQL Row-Level Security. RLS **no** es requisito del Hito 0.

### VD-010 — Cuenta global, membresías y roles

**Estado:** CONFIRMADA

**Decisión:** una cuenta global `User` puede pertenecer a varias organizaciones mediante `OrganizationMembership`; cada membresía tiene **un rol y un estado independientes**.

**Roles del MVP:** `ADMIN`, `AGENT`, `CUSTOMER` dentro de cada organización. Un operador global puede provisionar organizaciones, pero **no** debe acceder automáticamente a información privada de clientes.

**Restricciones conceptuales:** correo de usuario único/normalizado globalmente; membresía única por pareja `(user_id, organization_id)`; agentes asignados y creadores de tickets pertenecen a la misma organización que el ticket.

**Consecuencias:** una cuenta puede ser agente en Empresa A y cliente en Empresa B, sin heredar permisos entre ambas.

### VD-011 — Invitaciones en lugar de autorregistro

**Estado:** CONFIRMADA

**Decisión:** los clientes son invitados por una organización; no existe autorregistro abierto.

**Reglas:** invitación con token seguro y expiración; al aceptar, reutilizar cuenta existente o crear una cuenta y generar membresía. Revocar/desactivar una membresía debe retirar acceso sin borrar el historial empresarial.

### VD-017 — Autorización en el backend

**Estado:** BASE DE DISEÑO

**Decisión:** utilizar Spring Security como marco de seguridad y definir autorización contextual sobre organización, rol, propiedad del ticket y visibilidad documental.

**Ejemplo:** `GET /api/organizations/{organizationId}/tickets/{ticketId}` requiere usuario autenticado, membresía activa, ticket de esa organización y permiso de lectura del ticket concreto.

**No negociable:** los clientes solamente consultan sus propios tickets; notas internas y documentos internos no se exponen a clientes. No se autorizan descargas de archivos por conocer una ruta privada.

### VD-018 — Estrategia concreta de autenticación web

**Estado:** RECOMENDADA; **NO CONFIRMADA**

**Propuesta:** sesiones de servidor mediante cookies `HttpOnly`/`Secure` con protección CSRF; frontend y API bajo el mismo origen mediante proxy cuando sea posible.

**Justificación:** evita implementar prematuramente emisión, almacenamiento, rotación y revocación de JWT y refresh tokens propios.

**Antes de implementar:** confirmar topología de despliegue, dominios, flujos de login/invitación y ciclo de sesión. Si se decide JWT/OIDC, documentarlo mediante un ADR nuevo.

---

## 5. Tickets, datos y conocimientos

### VD-012 — Modelo de tickets

**Estado:** CONFIRMADA como alcance; BASE DE DISEÑO para detalles del esquema

**Estados iniciales:** `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`.  
**Prioridades:** `LOW`, `MEDIUM`, `HIGH`.

**Entidades del módulo:** `Ticket`, `TicketComment`, `TicketAttachment`.

**Reglas:** asignación manual a agentes de la misma organización; comentarios `PUBLIC`/`INTERNAL`; descargas autorizadas; clientes solo gestionan sus propias solicitudes. La máquina exacta de transiciones y acciones permitidas se define en el Hito 2.

### VD-013 — Alcance del correo

**Estado:** CONFIRMADA

**Decisión:** el email sirve para **crear tickets** y **enviar notificaciones salientes**. Las respuestas y comentarios posteriores se realizan en el portal web. **No se implementa sincronización bidireccional de respuestas por correo.**

**Seguridad:** validar autenticidad de webhooks, asociar cada bandeja con su organización, comprobar remitente autorizado, deduplicar mensajes/eventos y aplicar límites.

**Pendiente:** proveedor de correo, dirección o bandeja por organización, política para remitentes desconocidos y estrategia concreta de envío.

### VD-015 — Base de datos y almacenamiento vectorial

**Estado:** BASE DE DISEÑO

**Decisión:** PostgreSQL para datos transaccionales y **pgvector** para embeddings de fragmentos de documentos.

**Motivos:** evitar operar dos motores de almacenamiento durante el MVP.

**Entidades de conocimiento:** `KnowledgeDocument`, `DocumentChunk`.

**Modelo de visibilidad:** `SHARED_WITH_CUSTOMERS` y `INTERNAL`; el asistente para clientes solo recupera contenido compartido con clientes. Los fragmentos deben retener identificación de la organización y de su fuente documental.

**Recomendación:** almacenamiento privado compatible con S3 para PDFs y adjuntos; proveedor y configuración aún pendientes.

### VD-016 — RAG dentro del monolito

**Estado:** CONFIRMADA para el alcance RAG; BASE DE DISEÑO para su implementación con Spring AI

**Decisión:** usar **Spring AI** en el backend para un motor de RAG compartido por agentes y clientes, aplicando políticas distintas por rol.

**Pipeline de ingesta:** validar PDF/artículo → extraer texto → fragmentar → embeddings → indexar en pgvector.  
**Pipeline de consulta:** autenticar → autorizar organización y rol → buscar fragmentos **autorizados** → generar respuesta fundamentada → citar las fuentes.

**Invariantes de seguridad:**

- Filtrar por organización y visibilidad **antes** de pasar contexto al modelo.
- Tratar los documentos como contenido no confiable ante *prompt injection*.
- No ejecutar acciones autónomas sobre tickets.
- Reconocer falta de evidencia y mostrar referencias comprobables.
- Evitar que fragmentos, logs o prompts mezclen información de distintas organizaciones.

**Pendiente:** proveedor de chat/embeddings, límites de consumo, medidas de evaluación y configuración concreta de modelos.

---

## 6. Herramientas, ejecución y calidad

### VD-019 — Herramientas y bibliotecas auxiliares

**Estado:** RECOMENDADA, sujetas a validación al crear el proyecto

| Aspecto | Recomendación |
|---|---|
| Build | Maven |
| API | Spring Web MVC / REST |
| Persistencia | Spring Data JPA / Hibernate |
| Migraciones | Flyway |
| Pruebas unitarias | JUnit y Mockito |
| Pruebas de integración | Testcontainers con PostgreSQL |
| Pruebas de seguridad | Spring Security Test |
| Modularidad | Spring Modulith Test / `ApplicationModules.verify()` |
| Observabilidad básica | Spring Boot Actuator + Micrometer |
| Entorno local | Docker Compose |
| Storage | Proveedor compatible con S3, con permisos privados |

**Regla:** no incorporar dependencias porque sean habituales en otros proyectos; cada nueva tecnología debe resolver una necesidad concreta.

### VD-020 — Plan incremental y definición de terminado

**Estado:** BASE DE DISEÑO

| Hito | Entregable verificable |
|---|---|
| 0 — Fundamentos | Backend arranca, PostgreSQL conectado, migraciones y test modular pasan |
| 1 — Identidad/organizaciones | Una cuenta pertenece a dos organizaciones con roles distintos; bloqueo del acceso cruzado |
| 2 — Tickets | Cliente crea/consulta su ticket; agente lo resuelve; permisos y adjuntos probados |
| 3 — Conocimiento | Artículos/PDF y fragmentos indexados y aislados por organización/visibilidad |
| 4 — RAG | Consultas de agentes y clientes con citas y sin filtración de datos |
| 5 — Correo/demo | Email crea ticket una vez; notificaciones y métricas básicas; demostración integral |

**Para marcar un hito como completado:** código presente en repositorio, comandos de ejecución documentados y pruebas ejecutadas con resultado reportado. No confundir diseño con implementación.

---

## 7. Entidades principales acordadas conceptualmente

> **No equivale al esquema físico definitivo.** No crear tablas ajenas al MVP ni asumir un DDL no aprobado.

| Módulo | Entidades / conceptos |
|---|---|
| `identity` | `User` |
| `organizations` | `Organization`, `OrganizationMembership`, `OrganizationInvitation` |
| `tickets` | `Ticket`, `TicketComment`, `TicketAttachment` |
| `knowledge` | `KnowledgeDocument`, `DocumentChunk` |
| `assistant` | Servicio de RAG; persistir conversaciones completas no es obligatorio |
| `communications` | `OrganizationInbox`, `InboundEmailRecord`, `NotificationOutbox` |

**Convenciones de datos recomendadas:** UUID para claves principales, `organization_id` en recursos empresariales, correos normalizados, referencias compuestas que eviten mezclas de tenant y migraciones versionadas con Flyway.

---

## 8. Riesgos que condicionan decisiones futuras

| Riesgo | Control o criterio de diseño |
|---|---|
| Filtración multiempresa | Validación de membresía, tenant scoping en consultas y tests de aislamiento |
| Acceso indebido a tickets | Políticas por rol + pertenencia del ticket; no solo UI |
| RAG recuperando documentos privados | Filtro por organización/visibilidad previo a generación |
| Prompt injection en PDFs | Tratar texto extraído como datos, no instrucciones |
| Duplicación de tickets por email | Idempotencia por identificador del evento/mensaje |
| Envíos perdidos o duplicados | Outbox/reintentos e idempotencia |
| Sobreingeniería | Un despliegue, seis módulos, ninguna plataforma adicional sin justificación |
| Costos de IA | Límites de entrada, tamaño de archivo, consultas y uso por organización |
| Riesgo de marca | VernuDesk provisional; no confundir nombre interno con registro comercial |

---

## 9. Decisiones abiertas: NO inventar respuestas

1. **Autenticación web definitiva:** sesiones recomendadas, pero elección pendiente de ratificación técnica.
2. **Proveedor LLM/embeddings:** servicio, modelos, presupuesto, límites y políticas de datos.
3. **Proveedor de correo:** entrada vía webhook, salida, direcciones por empresa y manejo de remitentes desconocidos.
4. **Proveedor de almacenamiento de objetos:** local/S3 compatible, límites y protección de archivos.
5. **Alta de organizaciones:** herramienta o flujo del operador de la plataforma.
6. **Esquema de BD final:** tablas, constraints, índices y reglas precisas de transición de tickets.
7. **Contratos REST definitivos:** payloads, paginación, errores, DTOs y estrategia de versionado.
8. **Configuración Angular:** versión de Angular/Node, librería de UI, manejo de estado y estrategia concreta de pruebas frontend (decidir antes de generar la aplicación).
9. **Despliegue de demo:** proveedor, dominios, certificados, sesiones y observabilidad.
10. **Registro de marca:** investigación final de VernuDesk/VERNU y similares antes de uso público comercial.

**Criterio para resolverlas:** tomar decisiones justo antes del hito que las necesite y documentar la solución en `docs/adr/`.

---

## 10. Plantilla ADR para cambios futuros

Ubicar nuevos ADRs como `docs/adr/NNNN-titulo-corto.md`.

```markdown
# ADR-NNNN: Título

- Fecha: AAAA-MM-DD
- Estado: Propuesto | Aceptado | Reemplazado
- Contexto: ¿Qué problema debemos resolver?
- Decisión: ¿Qué alternativa escogemos?
- Alternativas: ¿Qué otras opciones consideramos?
- Consecuencias positivas: ...
- Consecuencias negativas / riesgos: ...
- Validación: ¿Cómo comprobamos que funciona?
- Sustituye a: ADR anterior, si corresponde
```

### Orden de precedencia para el agente

1. Requisitos y cambios explícitamente confirmados en la conversación más reciente.
2. ADRs aceptados en el repositorio, siempre que no contradigan una decisión posterior.
3. Este registro de decisiones.
4. `VERNUDESK_CONTEXT.md` como contexto completo del producto.
5. Recomendaciones de documentación de frameworks, aplicadas solo si son compatibles con el proyecto.

**Instrucción operativa:** empezar por el Hito 0. No crear módulos funcionales completos ni integrar un proveedor de IA antes de contar con aplicación, migraciones y prueba de modularidad ejecutables.
