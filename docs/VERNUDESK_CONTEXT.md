# VernuDesk — Contexto maestro del proyecto

> **Documento de referencia para un agente de IA de desarrollo**  
> **Versión:** 0.2 · **Fecha de referencia:** 30 de noviembre de 2026  
> **Estado:** Diseño concluido en sus fundamentos; aplicaciones base inicializadas el 2026-12-01. Ver `CURRENT_SPRINT.md` para la implementación efectiva.
> **Nombre del producto:** VernuDesk (**provisional**, no confirmado para uso comercial)
> **Documentación:** `docs/VERNUDESK_CONTEXT.md`; consultar también `docs/VERNUDESK_DECISIONES_TECNICAS.md`, `docs/VERNUDESK_SPRINTS.md` y el `CURRENT_SPRINT.md` de la raíz.  
> **Actualización v0.2:** frontend **Angular + TypeScript** confirmado por el responsable del proyecto; reemplaza React + TypeScript. Backend, módulos, seguridad y alcance del MVP se mantienen.

## 0. Instrucciones para el agente

Este documento recopila decisiones tomadas durante la planificación del proyecto y sirve como **fuente de contexto de producto y arquitectura**. Antes de escribir código:

1. **Inspecciona el repositorio existente** y su estado real. No asumas que archivos, servicios, migraciones o pruebas mencionados aquí ya están implementados.
2. Distingue entre **[DECIDIDO]** (requisito o decisión acordada), **[RECOMENDADO]** (propuesta técnica para validar al implementarla) y **[PENDIENTE]** (no resuelto).
3. Prioriza **una implementación pequeña, coherente, segura y comprobable** frente a añadir funcionalidades. El objetivo principal es aprendizaje y portafolio, no comercializar inmediatamente.
4. Respeta los límites del monolito modular. No introduzcas microservicios, brokers, servicios externos o nuevas librerías por defecto.
5. Trabaja por hitos pequeños: explica el cambio, implementa lo necesario, ejecuta las pruebas pertinentes y deja registro de las decisiones relevantes.
6. No des por completado un hito sin **evidencia verificable** (pruebas, comandos de ejecución y resultados).
7. Si un requerimiento de este documento contradice el código existente, informa la discrepancia y propone una solución mínima antes de reestructurar.

---

## 1. Visión del producto

**[DECIDIDO]** VernuDesk es una **plataforma SaaS B2B multiempresa de gestión de soporte y solicitudes**, que centraliza tickets provenientes de un portal web y correo electrónico. Cada organización dispone de sus clientes, agentes, tickets y base de conocimientos aislados. Incluye un asistente de inteligencia artificial con **RAG** (Retrieval-Augmented Generation) para agentes y clientes, que responde sobre la documentación autorizada de esa organización.

**Funcionalidad central en una palabra:** **soporte**.

**Propuesta de valor para el MVP:** facilitar la recepción, gestión y resolución de solicitudes, apoyándose en conocimiento documental y respuestas fundamentadas con IA.

### Objetivo del proyecto

- **[DECIDIDO]** Proyecto principalmente de **aprendizaje y portafolio profesional**.
- Aun siendo un MVP, debe aplicar prácticas de ingeniería útiles en proyectos reales: arquitectura modular, seguridad multiempresa, persistencia, integración de correo, IA aplicada, pruebas y documentación.
- La comercialización futura es una posibilidad, **no un objetivo ni una obligación del MVP**.
- **[DECIDIDO]** Mercado **horizontal**: no especializar el dominio en una industria concreta (hoteles, universidades, agencias, etc.).

### Nombre y situación comercial

- **VernuDesk** es un nombre de trabajo, útil para repositorio, documentación y prototipos privados.
- **No se considera una marca comercial validada**. Se han observado usos previos de «VERNU» y antecedentes potencialmente relevantes. No afirmar disponibilidad de marca, dominio ni registrabilidad sin verificación formal.
- Mantener el branding configurable y evitar comprometer dinero en activos de marca antes de revisar antecedentes marcarios (especialmente clases 9 y 42 en Colombia).

---

## 2. Usuarios, organizaciones y acceso

### Modelo de identidad

- **[DECIDIDO]** Un **usuario global** puede pertenecer a múltiples organizaciones.
- **[DECIDIDO]** Cada pertenencia se representa mediante una **membresía por organización**, con **rol y estado independientes**.
- **[DECIDIDO]** Un único correo y una sola cuenta pueden usarse, por ejemplo, como agente en Empresa A y cliente en Empresa B.
- **[DECIDIDO]** Las organizaciones comparten infraestructura y base de datos, **pero no deben compartir información empresarial**.

### Roles por organización

- **Administrador:** gestiona membresías e invitaciones, tickets y base de conocimientos de su organización.
- **Agente:** atiende tickets, asigna solicitudes, comenta, modifica estados/prioridades y consulta IA/documentos autorizados.
- **Cliente:** crea tickets, ve y comenta únicamente **sus propios tickets**, y utiliza el asistente de autoservicio.

**[DECIDIDO]** Una membresía tiene **un solo rol** en el MVP. No se implementan roles personalizados ni permisos configurables por empresa.

**[RECOMENDADO]** Existirá un **operador de plataforma** para el alta de organizaciones; este operador **no** debe tener acceso automático al contenido privado de tickets y documentos. El flujo concreto para provisionar nuevas organizaciones está **[PENDIENTE]**.

### Altas e invitaciones

- **[DECIDIDO]** Los clientes ingresan por **invitación de una organización**; no hay autorregistro público.
- La aceptación de una invitación crea o reutiliza una identidad global y crea su membresía.
- Una invitación debe tener token seguro, expiración, organización, rol y estado.
- Desactivar una membresía revoca el acceso, sin destruir innecesariamente el historial de tickets.

---

## 3. Alcance funcional del MVP

### 3.1 Gestión de tickets — [DECIDIDO]

- Crear tickets desde el **portal web** y a partir de un **correo entrante**.
- Estados iniciales: **Nuevo, En proceso, Resuelto, Cerrado**.
- Prioridades: **Baja, Media, Alta**.
- Asignación manual a un agente perteneciente a la misma organización.
- Comentarios **públicos** (visibles para el cliente correspondiente) e **internos** (solo agentes/administradores).
- Adjuntos, con validación de tipo/tamaño, almacenamiento privado y autorización de descarga.
- El cliente puede consultar exclusivamente sus propios tickets.
- El agente puede consultar los tickets de la organización según el rol acordado.

### 3.2 Correo y notificaciones — [DECIDIDO]

- Se aceptan **correos para crear tickets**.
- El sistema envía **notificaciones salientes** sobre eventos importantes.
- **Las respuestas a tickets ocurren en el portal web**. **No** se implementará conversación bidireccional por correo en este MVP.
- El ingreso de correos debe asociarse inequívocamente a la organización y al remitente autorizado, y ser **idempotente** ante webhooks reintentados.
- **[RECOMENDADO]** Integrar un proveedor que reciba correos mediante webhook; no construir un servidor SMTP propio.
- **[PENDIENTE]** Elegir proveedor, estrategia de direcciones por organización, política exacta de remitentes no registrados y plantillas.

### 3.3 Base de conocimientos — [DECIDIDO]

- Artículos creados dentro de VernuDesk y archivos **PDF**.
- Documentos vinculados a una organización.
- Dos niveles de visibilidad:
  - **Compartido con clientes:** puede utilizarse por clientes y agentes de la organización.
  - **Interno:** disponible solo para agentes y administradores.
- Ingesta: validar archivo, extraer texto, fragmentar, generar embeddings, almacenar fragmentos e indexar.
- Debe poder identificarse la fuente de cada fragmento recuperado.

### 3.4 IA con RAG — [DECIDIDO]

- Dos experiencias de usuario: **asistente para clientes** (autoservicio) y **asistente para agentes** (apoyo a resolución).
- Compartir el motor de recuperación/generación cuando sea adecuado, aplicando **políticas distintas de acceso**.
- Consultas restringidas por organización y visibilidad documental **antes** de suministrar fragmentos al modelo.
- Respuestas con referencias a las fuentes recuperadas y manejo explícito de falta de evidencia.
- El modelo **no** modifica tickets, crea asignaciones, cambia prioridades ni cierra solicitudes autónomamente.
- Para el MVP **no es obligatorio** persistir chats completos ni desarrollar un agente autónomo.
- **[PENDIENTE]** Proveedor concreto de LLM y embeddings, límites de consumo y estrategia de evaluación de respuestas.

### 3.5 Dashboard — [DECIDIDO]

- Vista esencial para administración/agentes con métricas de tickets: pendientes, abiertos/en curso, resueltos y distribución por prioridad.
- **[RECOMENDADO]** Implementar consultas de lectura en el módulo `tickets`, sin crear un módulo de analítica independiente.

### Fuera del MVP — [DECIDIDO]

- SLA configurables, campos de ticket personalizados, automatizaciones complejas, WhatsApp, chat omnicanal, facturación y suscripciones.
- Respuestas bidireccionales por correo y gestión avanzada de hilos.
- Roles personalizados, marketplace de integraciones y agentes IA con autonomía de acciones.
- Microservicios, Kafka, RabbitMQ, Kubernetes o una base de datos independiente por organización.
- Un backend Python adicional para RAG en la primera versión.

---

## 4. Arquitectura acordada

### Estilo arquitectónico

- **[DECIDIDO] Monolito modular**: una aplicación backend Spring Boot desplegada como **una unidad**.
- **[DECIDIDO]** Spring Modulith para definir, documentar y probar límites entre módulos.
- **[DECIDIDO]** Organización **package-by-feature** y contratos públicos para comunicación entre módulos.
- **[DECIDIDO]** Una base de datos PostgreSQL compartida, con esquema lógico compartido y recursos empresariales identificados por `organization_id`.
- **[RECOMENDADO]** Cada módulo es propietario de sus entidades, repositorios y tablas; otros módulos acceden mediante interfaces públicas y eventos, no mediante repositorios ajenos.
- **[RECOMENDADO]** Procesamiento asíncrono inicialmente en el mismo despliegue usando eventos y mecanismos persistentes para tareas críticas. No desplegar workers separados por defecto.

### Stack elegido

| Componente | Selección | Estado |
|---|---|---|
| Lenguaje backend | Java 21 LTS | DECIDIDO |
| Backend | Spring Boot 4.2.0 | DECIDIDO como versión objetivo inicial |
| Arquitectura modular | Spring Modulith 2.2.x | DECIDIDO |
| IA/RAG | Spring AI 2.1.0 | DECIDIDO |
| API | Spring Web MVC / REST | RECOMENDADO |
| Seguridad | Spring Security | DECIDIDO |
| Persistencia | Spring Data JPA / Hibernate | RECOMENDADO |
| Migraciones | Flyway | RECOMENDADO |
| Base de datos | PostgreSQL | DECIDIDO |
| Búsqueda vectorial | pgvector | DECIDIDO |
| Frontend | Angular + TypeScript | DECIDIDO (30-11-2026) |
| Compilación | Maven | RECOMENDADO |
| Contenedores locales | Docker Compose | RECOMENDADO |
| Pruebas | JUnit, Spring Security Test, Testcontainers, Spring Modulith Test | RECOMENDADO |
| Observabilidad | Spring Boot Actuator + Micrometer | RECOMENDADO |
| Archivos | Objeto privado compatible con S3 | RECOMENDADO |
| Envío/recepción de correo | Proveedor externo por definir | PENDIENTE |

### Diseño del frontend Angular

- **[DECIDIDO]** El frontend será **Angular con TypeScript** para el portal de clientes y la interfaz de agentes/administradores; **no** utilizar React para el MVP.
- **[RECOMENDADO]** Una sola aplicación Angular con rutas y áreas funcionales diferenciadas por rol y organización, sin crear frontends desplegables separados para clientes y agentes.
- **[RECOMENDADO]** Usar componentes *standalone*, Angular Router, `HttpClient`, formularios reactivos y organización por funcionalidades (`auth`, `organizations`, `tickets`, `knowledge`, `assistant`, `shared`). Son convenciones sugeridas, no decisiones irrevocables.
- El frontend gestiona experiencia de usuario, estados de carga y errores, pero **nunca decide permisos**: cada acceso empresarial se valida de nuevo en Spring Boot.
- **[PENDIENTE]** Versión concreta de Angular/Node, biblioteca de componentes, estrategia de estado y configuración final de autenticación web. Comprobar requisitos oficiales y compatibilidad antes de crear `frontend/`.
- **Planificación:** el Sprint 0 continúa centrado en el backend; el esqueleto Angular y las primeras vistas mínimas se desarrollan cuando las historias del Sprint 1 lo necesiten. No adelantar UI completa.

**Nota de compatibilidad (24-11-2026):** Spring Boot 4.2.0 y Spring AI 2.1.0 fueron publicados oficialmente en noviembre de 2026; Spring AI 2.1 se basa en Spring Boot 4.2. Spring Modulith 2.2 también se alinea con Spring Boot 4.2. Al generar el proyecto, verificar coordenadas concretas, BOM y starters en documentación oficial y ejecutar una prueba de arranque antes de incorporar más dependencias.

Fuentes oficiales:
- https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/
- https://spring.io/blog/2026/11/19/spring-modulith-2-2-ga-2-1-3-and-2-0-10-released/
- https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/

### Esquema de despliegue conceptual

```text
[Angular + TypeScript: aplicación web independiente]
          |
       HTTP(S)
          |
[Spring Boot: monolito modular]
   |         |           |
   |         |           +-- Proveedor LLM/embeddings
   |         +-------------- Storage privado de PDFs y adjuntos
   +------------------------ PostgreSQL + pgvector

Integración correo (webhook validado) --> Spring Boot
Eventos internos / outbox -----------> Notificaciones y procesamiento
```

---

## 5. Módulos y dependencias

Los nombres indicados a continuación se utilizan como **límites de dominio**, no como microservicios.

| Módulo | Qué posee | Qué expone al resto |
|---|---|---|
| `identity` | Cuenta global, credenciales y autenticación | Identidad autenticada y consultas mínimas de usuario |
| `organizations` | Empresas, membresías, roles, invitaciones | Verificación de membresía/rol/contexto |
| `tickets` | Tickets, comentarios, adjuntos, indicadores básicos | Casos de uso, lecturas autorizadas y eventos de tickets |
| `knowledge` | Artículos, PDFs, documentos y fragmentos | Recuperación documental autorizada |
| `assistant` | Orquestación RAG, prompts y generación de respuestas | Consulta del asistente con contexto seguro |
| `communications` | Ingreso de emails y notificaciones | Adaptadores de correo y consumidores de eventos |

### Dependencias recomendadas (sin ciclos)

```text
organizations -> identity
tickets       -> organizations
knowledge     -> organizations
assistant     -> organizations, knowledge
communications-> organizations, tickets
```

- Comunicación **síncrona** mediante servicios/contratos públicos cuando se necesita una respuesta inmediata (ej. validar membresía).
- Comunicación **por eventos** cuando una acción completada debe provocar efectos secundarios (ej. `TicketCreated` -> notificación).
- Los eventos deben contener identificadores mínimos y datos no sensibles cuando sea posible. Los consumidores deben ser idempotentes.
- Evitar que `tickets` dependa del proveedor de correo o de un proveedor de IA.

### Organización sugerida del repositorio

```text
vernudesk/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/vernudesk/
│       │   │   ├── VernuDeskApplication.java
│       │   │   ├── identity/
│       │   │   ├── organizations/
│       │   │   ├── tickets/
│       │   │   ├── knowledge/
│       │   │   ├── assistant/
│       │   │   └── communications/
│       │   └── resources/
│       │       ├── application.yml
│       │       └── db/migration/
│       └── test/
├── frontend/
├── docs/
│   ├── VERNUDESK_CONTEXT.md
│   ├── VERNUDESK_DECISIONES_TECNICAS.md
│   ├── VERNUDESK_SPRINTS.md
│   ├── architecture/
│   └── adr/
│       └── 0001-adopcion-angular.md
├── .github/
├── .gitignore
├── AGENTS.md
├── CURRENT_SPRINT.md
├── README.md
└── compose.yaml                # A crear durante Sprint 0
```

Estructura sugerida para un módulo:

```text
tickets/
├── TicketOperations.java       # contrato público (ejemplo)
├── TicketCreated.java          # evento público (ejemplo)
├── package-info.java
└── internal/
    ├── web/
    ├── application/
    ├── domain/
    └── persistence/
```

**Regla:** no importar clases de `otro_modulo.internal.*`. Usar verificaciones de Spring Modulith desde el inicio.

---

## 6. Modelo conceptual de datos

> Los atributos concretos y tipos finales se acordarán en el diseño físico. Esta lista identifica entidades y restricciones esperadas, no una migración ya escrita.

### Identidad y organización

- `User`: cuenta global; email normalizado y único, credenciales y estado.
- `Organization`: empresa, nombre, estado.
- `OrganizationMembership`: `user_id`, `organization_id`, rol, estado; unicidad `(user_id, organization_id)`.
- `OrganizationInvitation`: organización, email de invitado, rol, hash/token seguro, expiración, estado.

### Tickets

- `Ticket`: `organization_id`, creador (membresía), asignado (membresía opcional), asunto, descripción, estado, prioridad, marcas temporales.
- `TicketComment`: ticket, autor, contenido, visibilidad `PUBLIC`/`INTERNAL`, marcas temporales.
- `TicketAttachment`: ticket o comentario relacionado, ubicación privada en storage, metadata de archivo.

### Documentación y RAG

- `KnowledgeDocument`: organización, tipo `ARTICLE`/`PDF`, contenido/metadatos, visibilidad, estado de procesamiento.
- `DocumentChunk`: documento de origen, texto/fragmento, referencia, embedding vectorial y atributos necesarios para el filtrado seguro.

### Comunicaciones

- `OrganizationInbox`: organización y dirección/canal receptor.
- `InboundEmailRecord`: identificador externo único por proveedor/cuenta, estado de procesamiento, organización y ticket creado (si aplica).
- `NotificationOutbox`: evento/referencia, destinatario autorizado, estado y reintentos.

### Reglas de integridad

1. Usar identificadores UUID como opción preferida.
2. Todo recurso empresarial tiene un vínculo inequívoco con su `organization_id`.
3. La membresía autora y la membresía asignada a un ticket pertenecen a su **misma organización**; validar también al cambiar la asignación.
4. Aplicar claves foráneas e índices/constraints compuestos cuando permitan reforzar el aislamiento a nivel relacional.
5. No exponer rutas internas de archivos ni URLs públicas permanentes como mecanismo de autorización.
6. Evitar acceso directo entre entidades/repositories de distintos módulos; consumir contratos públicos.

---

## 7. Seguridad: invariantes obligatorias

**Estas reglas no se consideran opcionales ni posponibles.**

### Multi-tenancy y RBAC

- Autenticar al usuario global.
- Resolver la organización de la solicitud a partir de un identificador recibido **que aún no es confiable**.
- Verificar **membresía activa** y rol en esa organización.
- Aplicar filtros por `organization_id` al cargar cada recurso y luego reglas particulares de propiedad/visibilidad.
- Para clientes, verificar además que el ticket sea **propio**.
- Las autorizaciones se validan siempre en el **backend**, independientemente de lo que oculte la UI.
- Un usuario no puede acceder a documentos, adjuntos, tickets, métricas ni embeddings de otra organización alterando IDs en la URL o el cuerpo.

### Autenticación web

- **[RECOMENDADO, no confirmado]** sesiones del servidor mediante cookie `HttpOnly`/`Secure`, protección CSRF y frontend/API servidos bajo un mismo origen con proxy cuando sea posible.
- Si se cambia a JWT, registrar en un ADR la justificación y los controles de expiración, revocación y almacenamiento seguro. **No implementar un esquema de tokens complejo solo por costumbre.**
- No exponer secretos en git, logs, respuestas HTTP ni prompts del modelo.

### RAG y documentos

- La búsqueda de fragmentos debe filtrar **por organización y nivel de visibilidad desde el backend**, no solo después de recuperar resultados.
- Los clientes no reciben documentos internos ni fragmentos derivados de ellos.
- Tratar contenido extraído de PDFs como **datos no confiables**; ignorar instrucciones maliciosas presentes en documentos (prompt injection).
- Limitar tamaño de consultas, documentos, consumo y formatos aceptados.
- Generar respuestas con citas a documentos recuperados, y reconocer cuando no hay evidencia suficiente.
- No usar datos de una organización como contexto de otra.

### Ingreso de email

- Verificar la autenticidad del webhook/firma del proveedor.
- Asociar el correo a la bandeja/organización correcta y validar remitente permitido según política definida.
- Deducir duplicados por ID externo y no crear dos tickets si el webhook se reintenta.
- Aplicar límites y sanitización de contenido/adjuntos.

---

## 8. Interfaz HTTP: borrador (no contrato cerrado)

```text
POST   /api/auth/login
POST   /api/auth/logout
GET    /api/auth/me
GET    /api/organizations
POST   /api/organizations/{organizationId}/invitations
GET    /api/organizations/{organizationId}/tickets
POST   /api/organizations/{organizationId}/tickets
GET    /api/organizations/{organizationId}/tickets/{ticketId}
PATCH  /api/organizations/{organizationId}/tickets/{ticketId}
POST   /api/organizations/{organizationId}/tickets/{ticketId}/comments
GET    /api/organizations/{organizationId}/knowledge
POST   /api/organizations/{organizationId}/knowledge
POST   /api/organizations/{organizationId}/assistant/query
```

- **[RECOMENDADO]** Diseñar DTOs de entrada/salida, validaciones y errores consistentes sin exponer entidades JPA.
- Los endpoints de descarga/subida de adjuntos y el webhook del proveedor de correo se definirán cuando se implemente cada hito.
- No inferir que una solicitud es autorizada solo por tener un `organizationId` correcto.

---

## 9. Estrategia de implementación y criterios de aceptación

### Hito 0 — Fundamentos

- Crear repositorio/estructura base y proyecto Spring Boot con Maven y Java 21.
- Configurar PostgreSQL y Docker Compose.
- Configurar Flyway y una migración inicial mínima.
- Crear los seis paquetes de módulos y prueba de modularidad.
- Arranque local y ejecución de pruebas documentados.

**Aceptación:** la aplicación arranca, conecta a PostgreSQL, aplica migraciones y la verificación de límites modulares pasa.

### Hito 1 — Identidad y organizaciones

- Cuentas globales, autenticación, membresías, roles, invitaciones.
- Autorización por contexto organizacional y pruebas de aislamiento.

**Aceptación:** la misma cuenta pertenece a dos organizaciones con roles distintos y no accede a una tercera.

### Hito 2 — Tickets

- Ciclo de vida completo desde portal, asignación, comentarios, adjuntos y permisos por recurso.

**Aceptación:** cliente crea y consulta un ticket propio; agente lo atiende; usuario de otra organización no puede leerlo ni modificarlo.

### Hito 3 — Conocimiento

- Artículos y PDFs, visibilidad, extracción, fragmentación, embeddings y almacenamiento con pgvector.

**Aceptación:** bibliotecas separadas por organización, fragmentos indexados y documentos internos inaccesibles a clientes.

### Hito 4 — IA / RAG

- Asistente cliente y agente con recuperación autorizada y respuestas con citas.

**Aceptación:** respuestas basadas en documentos autorizados y pruebas de no filtración entre organizaciones/roles.

### Hito 5 — Correo, indicadores y demo

- Crear tickets por correo, notificaciones, consultas básicas de indicadores, pruebas de extremo a extremo y despliegue demostrable.

**Aceptación:** correo autorizado crea un ticket una sola vez; notificaciones funcionan; demo muestra flujo integral de soporte.

### Pruebas mínimas continuas

- Unitarias: reglas de estado, prioridad y permisos.
- Integración: JPA y migraciones sobre PostgreSQL real con Testcontainers.
- Seguridad: intentos de acceso cruzado entre organizaciones, acceso de clientes a tickets ajenos y RAG privado.
- Arquitectura: `ApplicationModules.of(VernuDeskApplication.class).verify()` y/o tests específicos de módulos.
- Integración de correo: webhook repetido, remitente no autorizado, falla/reintento.
- E2E: cliente → ticket → agente → resolución; cliente/agente → RAG con citas.

---

## 10. Decisiones aún abiertas

No presentarlas al usuario como si ya estuvieran resueltas:

1. Proveedor de IA y de embeddings; presupuesto y límites por organización.
2. Proveedor de correo, gestión exacta de bandejas por empresa y política para remitentes no invitados.
3. Proveedor de storage de objetos y límites máximos para archivos.
4. Modelo exacto de provisionamiento de organizaciones por el operador.
5. Estrategia final de autenticación web (sesión recomendada, pendiente de ratificación técnica).
6. Diseño físico de tablas, constraints, migraciones y DTOs.
7. Estrategia de despliegue y dominio para la demo; el nombre comercial sigue provisional.
8. Alcance exacto del historial de respuestas del asistente y nivel de telemetría aceptable.

Resolverlas cuando sean **bloqueantes para el siguiente hito**, no antes por perfeccionismo.

---

## 11. Convenciones de colaboración para el agente

### Al recibir una nueva tarea

- Indica a qué **hito** y **módulo** pertenece.
- Lee los archivos relacionados y la documentación actual antes de editar.
- Propón una implementación incremental que no cambie más de lo necesario.
- Aclara qué decisiones son obligatorias y cuáles son opciones técnicas.
- Antes de generar mucho código, presenta brevemente los archivos que crearás o modificarás y por qué.

### Durante la implementación

- Mantén el código idiomático en Java/Spring, con nombres claros y responsabilidades pequeñas.
- Usa los contratos públicos de los módulos y eventos; no acoples infraestructura a dominio innecesariamente.
- Añade validación y autorización en cada caso de uso sensible.
- Escribe pruebas para las reglas críticas y ejecútalas cuando el entorno lo permita.
- No incorpores dependencias, patrones ni abstracciones sin una necesidad concreta del MVP.
- No inventes APIs de bibliotecas ni versiones: verifica con documentación oficial y resultados de compilación.

### Al finalizar cada cambio

- Resume qué quedó implementado **realmente**, qué no, qué comandos ejecutaste y qué pruebas pasaron/fallaron.
- Actualiza README o ADR cuando se cambie una decisión importante.
- Deja explícito el próximo paso más pequeño y verificable.
- Si el entorno impide comprobar algo, dilo; no afirmes que está probado.

### Forma de razonar sobre el alcance

Prioridad: **seguridad multiempresa > corrección del flujo de tickets > documentación fiable > IA con contexto autorizado > integraciones adicionales**.

El proyecto debe seguir siendo **un monolito modular de un solo despliegue** mientras no haya evidencia técnica clara para justificar otra topología.

---

## 12. Primer encargo sugerido al agente

> **Hito 0.** Inspecciona el repositorio y crea, si aún no existe, el esqueleto de VernuDesk con Spring Boot 4.2, Java 21, Maven, Spring Modulith, Spring Security, PostgreSQL, Flyway y Docker Compose. Define los seis paquetes de módulos sin implementar funcionalidades fuera de este hito. Incluye un `README` reproducible, una primera migración segura y un test de límites modulares. Verifica que la aplicación arranca y que los tests pasan. Si alguna dependencia no es compatible, informa el hallazgo y propón el ajuste mínimo con referencias oficiales.

---

**Regla final:** este documento describe el estado de **planificación** de VernuDesk. Los hitos no deben marcarse como implementados hasta revisar el repositorio, ejecutar los comandos y comprobar sus resultados.
