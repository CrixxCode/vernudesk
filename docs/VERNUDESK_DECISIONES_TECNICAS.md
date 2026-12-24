# VernuDesk — Registro de decisiones técnicas y de arquitectura

> **Versión del documento:** 0.3  
> **Fecha de corte:** 9 de diciembre de 2026  
> **Estado del proyecto:** Sprints 0 a 4 completados (el último, el 2026-12-23); Sprint 5 en curso. Estado real en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).  
> **Documento complementario:** [`VERNUDESK_CONTEXT.md`](./VERNUDESK_CONTEXT.md)  
> **Nombre de trabajo:** **VernuDesk** (provisional; no validado como marca)
> **Ubicación:** `docs/VERNUDESK_DECISIONES_TECNICAS.md`. Es el **registro oficial de decisiones** del proyecto (equivale a `DECISIONS.md`). Las rutas `docs/...` citadas sin enlace se interpretan desde la raíz del repositorio.  
> **Cambio de arquitectura del 30-11-2026:** la decisión **VD-014** adopta **Angular + TypeScript** y sustituye React. Véase [`adr/0001-adopcion-angular.md`](./adr/0001-adopcion-angular.md).  
> **Actualización v0.3 (registrada el 09-12-2026):** se incorporan las decisiones VD-021 a VD-031 (roles con Propietario, RBAC por ámbito, roles de plataforma, nueve módulos, RLS, esquemas por dominio, UUID v7, procesamiento asíncrono fiable, auditoría, diseño de datos v1.0 y Application Shell). Sustituyen total o parcialmente a VD-007, VD-009 y VD-010. La fecha exacta de aprobación de estas decisiones por el responsable no consta en el repositorio; la fecha indicada es la de registro.

## 0. Propósito y reglas de interpretación

Este documento registra las decisiones tomadas durante la definición de VernuDesk, sus motivos y sus consecuencias. Está pensado para que un agente de IA, un desarrollador o un futuro colaborador entienda **por qué** se eligió una solución, y no solo **qué** herramientas se nombraron.

### Convención de estados

- **CONFIRMADA:** decisión seleccionada explícitamente por el responsable del proyecto o acordada como requisito funcional del MVP.
- **BASE DE DISEÑO:** decisión arquitectónica que forma parte de la propuesta adoptada y debe respetarse durante el arranque, aunque algunos detalles de implementación puedan refinarse.
- **RECOMENDADA:** propuesta razonada, **todavía no ratificada** como decisión inmutable. Puede ajustarse con un ADR.
- **PENDIENTE:** todavía no se ha escogido una solución.
- **SUSTITUIDA / SUSTITUIDA PARCIALMENTE:** decisión reemplazada (total o parcialmente) por otra posterior. Su texto se conserva como historial; la decisión que la sustituye prevalece.

**Estado de implementación:** el estado de una decisión indica si está aprobada, no si está implementada. Lo implementado se comprueba en el código y en [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md).

**Regla para el agente:** no convertir una recomendación en requisito definitivo sin indicarlo. No agregar funcionalidades fuera del MVP, no asumir que un archivo existe solo porque aparece en esta documentación y registrar cualquier cambio relevante en un ADR. Cuando la implementación contradiga este documento, explicar la discrepancia antes de reestructurar el código.

---

## 1. Resumen ejecutivo de decisiones

| ID | Decisión | Estado |
|---|---|---|
| VD-001 | Proyecto de aprendizaje y portafolio; SaaS horizontal de soporte | CONFIRMADA |
| VD-002 | `VernuDesk` como nombre provisional de trabajo | CONFIRMADA |
| VD-003 | MVP con portal, tickets, email de entrada/notificaciones, artículos/PDF y RAG | CONFIRMADA |
| VD-004 | Backend con Spring Boot y Java | CONFIRMADA; versión de Java SUSTITUIDA por VD-034 |
| VD-005 | Monolito modular: un backend y un despliegue | CONFIRMADA |
| VD-006 | Spring Modulith y organización de paquetes por funcionalidad | BASE DE DISEÑO |
| VD-007 | Seis módulos de negocio con contratos públicos | SUSTITUIDA por VD-024 |
| VD-008 | Contratos públicos y eventos internos para comunicar módulos | BASE DE DISEÑO |
| VD-009 | Multiempresa en PostgreSQL compartido con aislamiento por organización | BASE DE DISEÑO; SUSTITUIDA PARCIALMENTE por VD-025 y VD-026 |
| VD-010 | Identidad global y RBAC por membresía (admin, agente, cliente) | CONFIRMADA; roles SUSTITUIDOS por VD-021 |
| VD-011 | Clientes por invitación, sin autorregistro público | CONFIRMADA |
| VD-012 | Gestión de tickets: estados, prioridades, comentarios y adjuntos | CONFIRMADA |
| VD-013 | Email entrante crea tickets; respuesta en portal; notificaciones salientes | CONFIRMADA |
| VD-014 | Angular + TypeScript como frontend, en reemplazo de React | CONFIRMADA |
| VD-015 | PostgreSQL + pgvector para datos relacionales y vectores | BASE DE DISEÑO |
| VD-016 | RAG para agentes y clientes con controles de visibilidad | CONFIRMADA / BASE DE DISEÑO |
| VD-017 | Spring Security y autorización siempre en backend | BASE DE DISEÑO |
| VD-018 | Sesiones HTTP con cookie y CSRF en vez de JWT propio | SUSTITUIDA por VD-033 |
| VD-019 | Maven, Flyway, JPA, Docker Compose, Testcontainers | RECOMENDADA; persistencia CONFIRMADA por VD-032 |
| VD-020 | Entregas incrementales: Hitos 0 a 5 y pruebas desde el inicio | BASE DE DISEÑO |
| VD-021 | Roles organizacionales: Propietario, Administrador, Agente y Cliente | CONFIRMADA |
| VD-022 | RBAC con catálogo de roles y permisos separados por ámbito | CONFIRMADA |
| VD-023 | Roles y permisos globales de plataforma, independientes de los organizacionales | CONFIRMADA |
| VD-024 | Nueve módulos de dominio (sustituye los seis de VD-007) | CONFIRMADA |
| VD-025 | Aislamiento multitenant en PostgreSQL con Row-Level Security | CONFIRMADA |
| VD-026 | Esquemas PostgreSQL separados por dominio | CONFIRMADA |
| VD-027 | UUID v7 para las entidades principales | CONFIRMADA |
| VD-028 | Procesamiento asíncrono y notificaciones con persistencia, reintentos e idempotencia | CONFIRMADA |
| VD-029 | Trazabilidad y auditoría de las acciones relevantes | CONFIRMADA |
| VD-030 | Diseño de base de datos v1.0 (`docs/database/`) como referencia del modelo de datos | CONFIRMADA como referencia; alcance MVP resuelto por VD-039 |
| VD-031 | Application Shell: alternativa D, sidebar colapsable, experiencia por rol y panel IA bajo demanda | CONFIRMADA |
| VD-032 | Spring Data JPA / Hibernate para la persistencia; Flyway mantiene el esquema | CONFIRMADA |
| VD-033 | Autenticación web con sesión de servidor, cookie y CSRF (resuelve P-1) | CONFIRMADA |
| VD-034 | Java 25 LTS como versión del backend (sustituye Java 21) | CONFIRMADA |
| VD-035 | Documentación OpenAPI y Swagger UI con springdoc, solo en el perfil `local` | CONFIRMADA |
| VD-036 | Catálogo RBAC en el esquema `organizations` y matriz de permisos v1 (resuelve P-12 y P-13) | CONFIRMADA |
| VD-037 | Flujo de invitaciones: enlace devuelto una vez, aceptación con el token como credencial, cuentas nuevas y reactivación | CONFIRMADA (entrega y verificación de correo provisionales hasta P-3) |
| VD-038 | Alta de organizaciones mediante una API interna del operador de plataforma, sin pantalla (resuelve P-5) | CONFIRMADA |
| VD-039 | El MVP vigente (VD-003, VD-012, VD-015) fija el alcance; el diseño de datos v1.0 queda como evolución posterior (resuelve P-11) | CONFIRMADA |
| VD-040 | Solo el personal (`tickets:update`) elige la prioridad al crear un ticket; los clientes lo crean con `MEDIUM` | CONFIRMADA |
| VD-041 | Ciclo de vida de los tickets: flujo guiado con reapertura desde `RESOLVED`, `CLOSED` final; asignar no cambia el estado | CONFIRMADA |
| VD-042 | Comentarios: un ticket cerrado solo admite notas internas; comentar nunca cambia el estado | CONFIRMADA |
| VD-043 | Adjuntos en el sistema de archivos tras `ObjectStorage` (módulo `storage`), metadatos en `tickets.ticket_attachments`, 10 MB y 5 archivos, lista cerrada de tipos (ADR-0009; resuelve P-4) | CONFIRMADA |
| VD-044 | Angular Aria, Angular CDK y Tailwind CSS v4 sobre los tokens de marca; sin librerías de componentes con estilos | CONFIRMADA |
| VD-045 | Gestión de la base de conocimientos: PDF de hasta 20 MB, borrado definitivo con su archivo y reemplazo del archivo conservando el documento | CONFIRMADA |
| VD-046 | Indexación asíncrona con una cola propia sin RLS de solo identificadores, contexto RLS para trabajos en segundo plano, extracción con PDFBox y límites (ADR-0010) | CONFIRMADA |
| VD-047 | IA solo con niveles gratuitos (Gemini: embeddings `gemini-embedding-001` de 768 dimensiones y chat Flash), PostgreSQL 17 con pgvector 0.8.7 y vectores en tabla propia con RLS (ADR-0011) | CONFIRMADA |
| VD-048 | Fragmentos de la base de conocimientos: un cambio de título, texto o archivo los borra en la misma transacción; despublicar o hacer interno los conserva y la búsqueda solo devuelve publicados y visibles | CONFIRMADA |
| VD-049 | Interfaz en inglés y español con `@angular/localize` y traducciones al arrancar; preferencia en el navegador; por defecto, el idioma del navegador con formatos `es-CO` (ADR-0012) | CONFIRMADA |
| VD-050 | Chat del asistente con `gemini-3.5-flash-lite` gratuito, una pregunta por respuesta, límites propios en memoria y registros sin contenido (ADR-0013) | CONFIRMADA; la conversación, SUSTITUIDA PARCIALMENTE por VD-051 |
| VD-051 | Conversación del asistente: historial de 4 turnos enviado por el navegador, dos búsquedas en los seguimientos y el modelo llamado siempre, con respuestas `CONVERSATION` sin fuentes (ADR-0014) | CONFIRMADA; el historial enviado por el navegador, SUSTITUIDO PARCIALMENTE por VD-052, y la pregunta de la segunda búsqueda, por VD-053 |
| VD-052 | Historial de conversaciones del asistente: versión mínima en PostgreSQL, solo para su autor, 30 días, fuentes resueltas al abrir y reanudación con `conversationId` (ADR-0015) | CONFIRMADA |
| VD-053 | La segunda búsqueda de un seguimiento une la pregunta a la última que no fue `CONVERSATION`, y sin ninguna no se hace | CONFIRMADA |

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

**Nota (09-12-2026):** la versión de Java queda **SUSTITUIDA** por VD-034 (Java 25 LTS). El resto de VD-004 sigue vigente. Texto original conservado:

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

**Estado:** SUSTITUIDA por [VD-024](#vd-024--nueve-módulos-de-dominio) (registrado el 09-12-2026). Se conserva como historial. Los seis módulos siguen siendo los **implementados** en el código; VD-024 añade `audit`, `governance` y `storage`.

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

**Recomendaciones de implementación:** eventos después de confirmar la operación, consumo idempotente, persistencia/reintentos para envíos críticos mediante mecanismos de Spring Modulith u outbox. No añadir RabbitMQ, Kafka ni un servicio worker independiente al arrancar. La persistencia, los reintentos y la idempotencia pasan a ser decisión confirmada en [VD-028](#vd-028--procesamiento-asíncrono-fiable).

### VD-014 — Frontend Angular + TypeScript (sustituye React)

**Estado:** CONFIRMADA · Actualizada el 30-11-2026

**Decisión:** desarrollar **una aplicación web Angular con TypeScript**, separada del backend Spring Boot, que ofrecerá el portal de clientes y el panel de agentes/administradores mediante una API HTTP/REST. React deja de ser parte del stack definido.

**Motivos:** preferencia expresa del responsable del proyecto; aprendizaje y experiencia práctica con Angular, manteniendo un frontend estructurado por funcionalidades.

**Consecuencias:** no modifica los seis módulos del monolito, el modelo multiempresa, el alcance del MVP ni los contratos del backend. El frontend **no** es autoridad sobre permisos: el backend debe verificar siempre identidad, membresía, rol y acceso al recurso.

**Convenciones recomendadas (no confirmadas como requisitos definitivos):** componentes *standalone*, Angular Router con carga diferida por áreas cuando aporte valor, `HttpClient` con tipos definidos, formularios reactivos y separación por funcionalidades (`auth`, `organizations`, `tickets`, `knowledge`, `assistant`, `shared`). Evitar añadir una librería global de estado por defecto.

**Pendiente:** elegir versión concreta de Angular y Node según compatibilidad oficial al iniciar `frontend/`, decidir biblioteca de interfaz (o ninguna) y ratificar estrategia de sesiones/cookies/CSRF, considerando la topología de frontend y API.

**Actualización (21-12-2026):** la biblioteca de interfaz queda decidida en [VD-044](#vd-044--angular-aria-angular-cdk-y-tailwind-css-en-el-frontend): Angular Aria y Angular CDK para el comportamiento y Tailwind CSS v4 sobre los tokens de marca para los estilos.

**Evidencia de decisión:** [`adr/0001-adopcion-angular.md`](./adr/0001-adopcion-angular.md). La aplicación base Angular se creó y verificó el 2026-12-01 por petición expresa; véanse [`adr/0002-inicializacion-de-aplicaciones.md`](./adr/0002-inicializacion-de-aplicaciones.md) y `CURRENT_SPRINT.md`. Las pantallas de VD-S1-09 siguen pendientes.

---

## 4. Identidad, organizaciones y seguridad

### VD-009 — Multiempresa de base de datos compartida

**Estado:** BASE DE DISEÑO · **SUSTITUIDA PARCIALMENTE** (09-12-2026): el «esquema lógico compartido» se sustituye por esquemas por dominio ([VD-026](#vd-026--esquemas-postgresql-por-dominio)) y la cuestión pendiente sobre RLS queda resuelta por [VD-025](#vd-025--row-level-security-en-postgresql). La base compartida, `organization_id` y las invariantes siguen vigentes.

**Decisión:** una **base de datos PostgreSQL compartida**, con esquema lógico compartido, y un `organization_id` para los recursos empresariales.

**Motivos:** reducir costes y complejidad sin sacrificar el ejercicio de aislamiento multi-tenant.

**Invariantes obligatorias:**

- Autenticar antes de autorizar operaciones empresariales.
- Resolver y validar una membresía activa dentro de la organización solicitada.
- Filtrar recursos por `organization_id` desde la consulta, no confiar en el ID enviado por la UI.
- Comprobar permisos de recurso además del rol general.
- Usar restricciones relacionales e índices/foreign keys compuestos donde ayuden a reforzar relaciones dentro de una misma organización.
- Mantener pruebas de acceso cruzado **entre organizaciones**.

**Pendiente (histórico, resuelto):** diseño físico exacto, restricciones específicas y si más adelante se incorpora PostgreSQL Row-Level Security. RLS **no** es requisito del Hito 0. → Resuelto por VD-025, VD-026 y VD-030: RLS aprobado; el Sprint 0 se cerró sin él y su fundación se planifica en el Sprint 1 (`VD-S1-01`).

### VD-010 — Cuenta global, membresías y roles

**Estado:** CONFIRMADA · La lista de roles queda **SUSTITUIDA** por [VD-021](#vd-021--roles-organizacionales-propietario-administrador-agente-y-cliente) (09-12-2026), que añade `OWNER`. El resto de la decisión sigue vigente.

**Decisión:** una cuenta global `User` puede pertenecer a varias organizaciones mediante `OrganizationMembership`; cada membresía tiene **un rol y un estado independientes**.

**Roles del MVP (histórico):** `ADMIN`, `AGENT`, `CUSTOMER` dentro de cada organización. Un operador global puede provisionar organizaciones, pero **no** debe acceder automáticamente a información privada de clientes.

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

**Estado:** **SUSTITUIDA** por VD-033 (09-12-2026). Texto original conservado:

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

**Conflicto abierto (09-12-2026):** el diseño de datos v1.0 ([`database/modules/TICKETS.md`](./database/modules/TICKETS.md)) propone prioridad `URGENT`, tipos de ticket, asignación obligatoria a equipo, categorías/subcategorías, etiquetas, relaciones/duplicados y estados en catálogo. Hasta que el responsable lo confirme (pendiente P-11 de la sección 9), **VD-012 sigue siendo el alcance vigente del MVP**.

**Resuelto (18-12-2026, VD-039):** VD-012 es el alcance del Sprint 2; las propuestas del diseño v1.0 quedan como evolución posterior.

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

**Conflicto abierto (09-12-2026):** el diseño de datos v1.0 añade la visibilidad `TEAM_RESTRICTED` (además de compartido con clientes e interno), versiones, traducciones y colecciones. Hasta su confirmación (P-11), el MVP mantiene las dos visibilidades de esta decisión. pgvector **no** está instalado todavía en el entorno local (imagen `postgres:17.12-alpine3.23`).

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

**Nota (22-12-2026):** VD-047 (ADR-0011) fija el proveedor: niveles gratuitos de Google Gemini para embeddings y chat. Siguen pendientes los límites de consumo, la evaluación y el modelo Flash concreto (`VD-S4-01`).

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

**Estado real (09-12-2026, `backend/pom.xml`):** implementados Maven (wrapper), Flyway con módulo PostgreSQL, Testcontainers, Spring Modulith, Actuator y Docker Compose. Desde `VD-S1-02`/`VD-S1-05` también Spring Data JPA (VD-032), Spring Security con Spring Security Test (VD-033) y Bean Validation.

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

## 6b. Decisiones registradas en la versión 0.3 (09-12-2026)

> Origen: instrucciones explícitas del responsable del proyecto y paquete de diseño de datos [`database/`](./database/README.md) (decisiones de sus fases 1–8 y ADR-001 a ADR-006 de ese paquete). **Estado de implementación:** VD-025 a VD-027 tienen implementada su base (roles, esquemas `identity`/`organizations`, contexto RLS, UUID v7) desde `VD-S1-01`; el resto no está implementado.

### VD-021 — Roles organizacionales: Propietario, Administrador, Agente y Cliente

**Estado:** CONFIRMADA · **Sustituye:** la lista de roles de VD-010

**Contexto:** VD-010 definía `ADMIN`, `AGENT` y `CUSTOMER`. El diseño de datos y el responsable añaden un propietario por organización.

**Decisión:** roles organizacionales predefinidos `OWNER` (Propietario), `ADMIN` (Administrador), `AGENT` (Agente) y `CUSTOMER` (Cliente). Una membresía tiene un único rol. Debe existir **un solo propietario activo por organización**. No hay roles personalizados en el MVP.

**Justificación:** separar la propiedad (responsable último, transferencia) de la administración operativa.

**Consecuencias:** VD-S1-02 debe modelar la unicidad del propietario (por ejemplo, índice único parcial sobre la membresía `OWNER` activa) sin duplicar la fuente de verdad en `organizations.owner_user_id`. La transferencia de propiedad figura en el diseño de datos, pero su planificación en el MVP está pendiente (P-11). El rol `OWNER` de una organización **no** concede privilegios de plataforma.

### VD-022 — RBAC con catálogo de roles y permisos por ámbito

**Estado:** CONFIRMADA

**Decisión:** autorización basada en roles con catálogo de roles, permisos y su relación, separados por ámbito `PLATFORM` u `ORGANIZATION` ([`database/RBAC.md`](./database/RBAC.md)). Los permisos siguen el formato `resource:action`. Roles y permisos se validan siempre en el backend (VD-017).

**Justificación:** permisos explícitos y comprobables por rol; preparación para una futura personalización sin cambiar el modelo.

**Consecuencias:** hay que cerrar una **matriz de permisos versionada** antes de implementar la autorización (P-13). Un rol y sus permisos deben pertenecer al mismo ámbito. RLS (VD-025) filtra filas; RBAC decide acciones; ambos son necesarios. **ADR recomendado** en `docs/adr/`.

### VD-023 — Roles globales de plataforma independientes

**Estado:** CONFIRMADA

**Decisión:** existen roles y permisos de plataforma (operador de VernuDesk), asignados globalmente e independientes de las membresías. El operador crea organizaciones e invita a su primer propietario o administrador, pero **no** obtiene acceso automático a tickets, documentos ni datos privados de las organizaciones.

**Consecuencias:** resuelve en parte la decisión abierta sobre el alta de organizaciones (el flujo); el mecanismo concreto (seed, CLI o administración interna) sigue pendiente para VD-S1-04. Los nombres y permisos de los roles de plataforma deben definirse en la matriz de P-13.

### VD-024 — Nueve módulos de dominio

**Estado:** CONFIRMADA · **Sustituye:** VD-007

**Decisión:** el monolito modular tendrá los módulos `identity`, `organizations`, `tickets`, `knowledge`, `assistant`, `communications`, `audit`, `governance` y `storage`. Sigue siendo **un solo despliegue** (VD-005) verificado con Spring Modulith (VD-006).

| Módulo | Responsabilidad | Estado en código |
|---|---|---|
| `identity` | Identidad global, credenciales, sesiones | Paquete vacío (Sprint 0) |
| `organizations` | Organizaciones, membresías, invitaciones, propiedad | Solo el contexto RLS interno (`VD-S1-01`) |
| `tickets` | Tickets, comentarios, adjuntos, indicadores | Paquete vacío (Sprint 0) |
| `knowledge` | Artículos, PDF, fragmentos, visibilidad | Paquete vacío (Sprint 0) |
| `assistant` | Orquestación RAG, respuestas y citas | Paquete vacío (Sprint 0) |
| `communications` | Correo entrante, notificaciones, outbox | Paquete vacío (Sprint 0) |
| `audit` | Auditoría transversal append-only | No creado |
| `governance` | Retención, privacidad, eliminación, exportación | No creado |
| `storage` | Metadatos de objetos privados | No creado |

**Consecuencias:** crear cada módulo nuevo cuando lo necesite su primera historia, actualizar `ApplicationModulesTests` (hoy exige exactamente seis módulos) y definir sus dependencias permitidas sin ciclos (P-14). La ubicación de las tablas RBAC (módulo/esquema) está pendiente (P-12).

### VD-025 — Row-Level Security en PostgreSQL

**Estado:** CONFIRMADA · **Resuelve:** el pendiente de RLS de VD-009

**Decisión:** las tablas empresariales con `organization_id` tendrán RLS desde su creación, como **defensa en profundidad** que se suma a la autorización del backend ([`database/MULTI_TENANCY.md`](./database/MULTI_TENANCY.md)). El contexto de organización se fija **por transacción** (`set_config('app.current_organization_id', …, true)`); sin contexto, las consultas no devuelven filas.

**Consecuencias:**
- La aplicación debe conectarse con un rol sin `SUPERUSER` ni `BYPASSRLS`, distinto del rol propietario de las migraciones. Hasta VD-S1-01 el backend usaba el superusuario creado por la imagen de PostgreSQL; desde VD-S1-01 usa `vernudesk_app` y Flyway usa `vernudesk_owner`.
- Las pruebas de RLS se ejecutan con el rol de la aplicación, nunca como superusuario.
- Workers y tareas de sistema procesan un tenant por transacción; no usar un rol con `BYPASSRLS` por comodidad.
- **Implementación (09-12-2026, `VD-S1-01`):** roles dueño/aplicación, contexto por transacción y patrón de política documentados en [ADR-0003](./adr/0003-roles-de-base-de-datos-y-rls.md).

### VD-026 — Esquemas PostgreSQL por dominio

**Estado:** CONFIRMADA · **Sustituye:** el «esquema lógico compartido» de VD-009

**Decisión:** un esquema PostgreSQL por dominio dentro de la misma base compartida (por ejemplo `identity`, `organizations`, `tickets`). No implica microservicios ni bases separadas.

**Consecuencias:** cada módulo es propietario de su esquema; las referencias entre esquemas deben ser explícitas. El diseño de datos propone un esquema llamado `authorization`, que es **palabra reservada en PostgreSQL** y obligaría a citarlo siempre entre comillas: su nombre o ubicación debe decidirse (P-12).

### VD-027 — UUID v7 para entidades principales

**Estado:** CONFIRMADA

**Decisión:** las entidades principales usan identificadores UUID v7; las relaciones dentro de una organización usan `UNIQUE (organization_id, id)` y claves foráneas compuestas cuando aporten integridad.

**Consecuencias:** PostgreSQL 17 (la versión del entorno local y de las pruebas) no incluye una función nativa `uuidv7()`. **Resuelto provisionalmente (P-15, `VD-S1-01`):** función SQL `public.uuid_generate_v7()` como valor por defecto de las claves primarias, sin extensiones y utilizable en *seeds* SQL; se sustituirá por la función nativa al actualizar PostgreSQL ([ADR-0003](./adr/0003-roles-de-base-de-datos-y-rls.md)).

### VD-028 — Procesamiento asíncrono fiable

**Estado:** CONFIRMADA · **Complementa:** VD-008

**Decisión:** notificaciones y procesamiento asíncrono (correo, indexación RAG, exportaciones) se persisten, admiten reintentos y son idempotentes. Los eventos de negocio que deban salir del proceso usan **Transactional Outbox** en la misma transacción que el cambio de negocio.

**Consecuencias:** sin brokers externos (Kafka/RabbitMQ siguen fuera del MVP). Consumidores idempotentes y estados de fallo/reintento. Se implementará en las historias de comunicaciones y conocimiento.

### VD-029 — Trazabilidad y auditoría

**Estado:** CONFIRMADA

**Decisión:** las acciones relevantes (cambios de roles y permisos, invitaciones, transferencias de propiedad, accesos denegados relevantes, operaciones de plataforma) quedan registradas en una auditoría transversal append-only, sin secretos ni datos sensibles ([`database/modules/AUDIT.md`](./database/modules/AUDIT.md)).

**Consecuencias:** el rol de la aplicación no puede modificar ni borrar registros de auditoría. El sprint en que se implementa el módulo `audit` y su alcance mínimo están pendientes de planificar (P-16).

### VD-030 — Diseño de base de datos v1.0 como referencia

**Estado:** CONFIRMADA como referencia de diseño · **Alcance MVP:** PENDIENTE

**Decisión:** el paquete [`docs/database/`](./database/README.md) (88 decisiones de diseño, ERD, diccionario de datos, multitenancy, RBAC, migraciones, índices, retención y backups) es la referencia del modelo de datos. Su catálogo de 99 tablas es una **visión completa**, no una lista de tablas a crear en el MVP; cada historia implementa solo las tablas que necesita.

**Conflictos que impiden adoptarlo sin matices:**
- Amplía el alcance de VD-003, VD-012 y VD-015 (equipos, empresas externas, tipos y categorías de ticket, prioridad `URGENT`, visibilidad por equipo, versiones y traducciones, conversaciones IA persistentes, límites de consumo, múltiples bandejas, resúmenes, gobierno de datos). Requiere confirmación (P-11).
- Su ejemplo de migraciones `V001__…` es incompatible con la migración existente `V1__bootstrap.sql` (Flyway las trataría como la misma versión). Las nuevas migraciones continúan desde `V2__`.
- Sus ADR (`database/adr/ADR-001` a `ADR-006`) usan una numeración distinta de `docs/adr/NNNN-…`; conviene consolidarlos (ver sección 10).
- El paquete aún no está versionado en Git (pendiente de commit).

### VD-031 — Application Shell

**Estado:** CONFIRMADA

**Decisión:** la estructura principal de la aplicación Angular usa la **alternativa visual D**, con **sidebar colapsable**, **experiencia adaptada según el rol** del usuario en la organización activa y el **asistente IA como panel lateral que se abre bajo demanda**.

**Consecuencias:** la adaptación por rol en la interfaz es solo de navegación y presentación; la autorización sigue en el backend (VD-017). El panel IA no tiene funcionalidad hasta el Sprint 4. **La descripción gráfica de la alternativa D no existe en el repositorio**; debe incorporarse a `docs/` antes de implementar el shell (P-17). No implementado.

**Actualización (18-12-2026):** descripción incorporada en [`design/shell/direction-approved.md`](./design/shell/direction-approved.md): el responsable eligió la dirección «Canvas» con el logotipo arriba, el selector de organización abajo, el sidebar colapsado a iconos y las tablas de «Console»; se registra como la alternativa D (resuelve P-17). La decisión no cambia.

---

## 6c. Decisiones registradas en el Sprint 1 (09-12-2026)

### VD-032 — Spring Data JPA para la persistencia

**Estado:** CONFIRMADA (aprobada por el responsable el 09-12-2026). Confirma la recomendación de persistencia de VD-019.

**Contexto:** `VD-S1-02` creó las tablas de identidad y organizaciones; hacía falta elegir la capa Java de acceso a datos.

**Decisión:** Spring Data JPA con Hibernate. Flyway sigue siendo el único dueño del esquema; Hibernate solo lo valida (`spring.jpa.hibernate.ddl-auto=validate`) y `open-in-view` está desactivado. Entidades y repositorios en `<módulo>/internal`; las referencias entre módulos se guardan como identificadores, sin asociaciones JPA entre módulos. Los identificadores generados por la aplicación son UUID v7 (`@UuidGenerator(style = VERSION_7)`, VD-027).

**Justificación:** estándar en Spring, coherente con la recomendación previa y con valor de aprendizaje. El contexto RLS fijado con `JdbcTemplate` se aplica a la misma conexión que usa Hibernate dentro de la transacción (probado en `OrganizationPersistenceIntegrationTests`).

**Consecuencias:** para insertar una organización hay que fijar el contexto con el identificador que Hibernate asigna al persistir y antes del *flush*. Las consultas complejas o masivas pueden usar SQL con `JdbcTemplate` cuando JPA no aporte valor.

### VD-033 — Autenticación web con sesión de servidor, cookie y CSRF

**Estado:** CONFIRMADA (aprobada por el responsable el 09-12-2026). **Sustituye a VD-018** y **resuelve P-1**.

**Decisión:** sesión de servidor con cookie `HttpOnly`, `SameSite=Lax` y `Secure` por defecto; protección CSRF con la cookie `XSRF-TOKEN` y la cabecera `X-XSRF-TOKEN` (patrón de Angular); inicio de sesión con correo y contraseña mediante endpoints JSON; contraseñas con `DelegatingPasswordEncoder` (bcrypt). Detalle en [ADR-0005](./adr/0005-autenticacion-web-con-sesion-y-csrf.md).

**Justificación:** evita emitir, rotar y revocar JWT propios; el navegador no maneja secretos de sesión; el cierre de sesión es inmediato.

**Consecuencias:** sesiones en memoria hasta que se decidan las sesiones persistentes; sin limitación de intentos ni auditoría de accesos todavía; el despliegue requiere HTTPS.

### VD-034 — Java 25 LTS para el backend

**Estado:** CONFIRMADA (aprobada por el responsable el 09-12-2026). **Sustituye** la versión de Java de VD-004 (Java 21 LTS) y de ADR-0002.

**Contexto:** Java 25 es la versión LTS más reciente (septiembre de 2025). El proyecto aún no tiene despliegue, CI ni imágenes de producción, por lo que el cambio es barato ahora y más costoso después. Una herramienta externa intentó la subida sin decisión registrada (incidencia en `CURRENT_SPRINT.md`); se descartó y el cambio se hace aquí de forma explícita.

**Decisión:** compilar y ejecutar el backend con Java 25 (`java.version` 25 en `backend/pom.xml`). Entorno de referencia: Eclipse Temurin 25.

**Justificación:** soporte más largo que Java 21; compatible con Spring Boot 4.2, Hibernate 7.4, Spring Security 7.2 y Testcontainers 2; acceso a las novedades del lenguaje; valor de aprendizaje y portafolio.

**Consecuencias:** cada entorno de desarrollo necesita el JDK 25; el *hosting* (P-9) y la futura CI deben ofrecer Java 25. No se reescribe código existente solo para usar nuevas características del lenguaje.

### VD-035 — Documentación OpenAPI y Swagger UI con springdoc, solo en local

**Estado:** CONFIRMADA (solicitada por el responsable el 09-12-2026). El alcance «solo en el perfil `local`» es la opción segura elegida al implementarla; ampliarlo requiere una decisión nueva.

**Contexto:** para probar la API a mano había que encadenar con scripts el token CSRF, el inicio de sesión y la cookie de sesión. Faltaba además una descripción navegable de los contratos HTTP.

**Decisión:** `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.2.1 (la línea compilada contra Spring Boot 4.2.0). El documento OpenAPI (`/v3/api-docs`) y Swagger UI (`/swagger-ui.html`) están **desactivados por defecto** (`springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`) y solo el perfil `local` los activa. `SecurityConfiguration` permite el `GET` anónimo a esas rutas únicamente cuando la documentación está activada; si no, siguen denegadas. Swagger UI reenvía la cookie `XSRF-TOKEN` en la cabecera `X-XSRF-TOKEN` (`springdoc.swagger-ui.csrf.enabled=true`), de modo que el flujo de ADR-0005 funciona desde el navegador. Cada módulo documenta sus endpoints con anotaciones de `io.swagger.v3.oas.annotations` en sus controladores; el cierre de sesión, que resuelve el filtro de seguridad, se documenta con un `OpenApiCustomizer` en `identity.internal`.

**Justificación:** herramienta estándar en Spring, sin servicios externos; acelera las pruebas manuales y documenta los contratos (requisito de la Definition of Done). Desactivarla fuera de local evita publicar la superficie completa de la API.

**Consecuencias:** nueva dependencia que hay que actualizar junto con Spring Boot. Swagger UI no sustituye las pruebas automatizadas (`ApiDocumentationIntegrationTests` y `ApiDocumentationDisabledIntegrationTests` comprueban ambos modos). Si algún día se publica la documentación fuera de local, habrá que decidir cómo protegerla.

### VD-036 — Catálogo RBAC en el esquema `organizations` y matriz de permisos v1

**Estado:** CONFIRMADA (aprobada por el responsable el 09-12-2026, con las siete recomendaciones de la propuesta). **Resuelve P-12 y P-13.** Detalle en [ADR-0006](./adr/0006-catalogo-rbac-y-matriz-de-permisos.md).

**Contexto:** VD-022 exigía un catálogo de roles y permisos por ámbito y una matriz versionada antes de implementar la autorización; faltaban su ubicación (el esquema `authorization` propuesto es palabra reservada) y la matriz.

**Decisión:**
- Tablas `roles`, `permissions`, `role_permissions` y `platform_user_roles` en el esquema `organizations`, propiedad del módulo `organizations`; sin módulo nuevo (VD-024 no cambia). Catálogo global, sin RLS y de solo lectura para el rol de aplicación; solo cambia con migraciones.
- El ámbito se garantiza con claves foráneas compuestas. Membresías e invitaciones conservan el código del rol con clave foránea al catálogo (sustituye al `CHECK` provisional de ADR-0004).
- Matriz v1: 21 permisos de organización y 3 de plataforma (`PLATFORM_OPERATOR`: `tenants:create`, `tenants:read`, `tenants:invite_first_admin`), según la tabla de ADR-0006.
- Respuestas del responsable: solo el `OWNER` gestiona a los `ADMIN` (`members:manage_admins`); los `AGENT` no invitan; los `CUSTOMER` no cierran ni resuelven tickets; el personal crea tickets solo como solicitante; el operador crea las organizaciones ya `ACTIVE` y solo se opera en organizaciones `ACTIVE`; a quien no es miembro activo se le responde `404` y al miembro sin permiso, `403`.

**Justificación:** autorización explícita y comprobable; el operador de plataforma no puede recibir permisos de organización; mínima complejidad para roles predefinidos.

**Consecuencias:** cambiar la matriz exige una migración nueva y una nueva versión de la matriz (la prueba `RbacCatalogIntegrationTests` compara *seeds*, constantes Java y matriz). Las asignaciones de plataforma solo las hace el rol dueño hasta resolver P-5. Si los permisos de plataforma crecen, se valorará extraer un módulo propio.

### VD-037 — Flujo de invitaciones (VD-S1-08)

**Estado:** CONFIRMADA (el responsable eligió las cuatro opciones recomendadas el 16-12-2026). La entrega del enlace y la falta de verificación del correo son **provisionales** hasta disponer de correo saliente (P-3, Sprint 5). Detalle en [ADR-0007](./adr/0007-aceptacion-de-invitaciones-y-contexto-rls.md).

**Contexto:** VD-011 exige invitaciones con token seguro y expiración que reutilicen o creen la cuenta. Faltaban cuatro decisiones: cómo llega el enlace sin correo, cómo se encuentra la invitación bajo RLS cuando quien acepta aún no es miembro, si se crean cuentas sin verificar el correo y qué pasa con una membresía desactivada.

**Decisión:**
- **Entrega:** la respuesta que crea la invitación devuelve una sola vez el token y el enlace; solo se guarda el SHA-256 del token. Quien invita comparte el enlace.
- **Aceptación:** el enlace lleva organización y token. Solo para aceptar, el backend fija el contexto de esa organización y busca por organización y hash del token; cualquier fallo responde el mismo `404`. Es una excepción documentada a la regla de AGENTS.md sobre el contexto RLS.
- **Cuentas:** si la dirección ya tiene cuenta, hay que aceptar desde su sesión; si no, el invitado elige nombre y contraseña y se crea la cuenta. Se acepta el riesgo de que quien tenga el enlace cree la cuenta de esa dirección.
- **Reingreso:** una membresía desactivada se reactiva con el rol invitado; invitar a un miembro activo da `409`.
- **Valores provisionales sin decisión aparte:** caducidad de 7 días (`INVITATIONS_TIME_TO_LIVE`), contraseña de 12 caracteres a 72 bytes, una invitación pendiente por dirección (`409`; la caducada se marca `EXPIRED` al reemplazarla).

**Justificación:** completa VD-011 sin adelantar el correo ni abrir RLS con funciones privilegiadas; todas las decisiones son reversibles.

**Consecuencias:** en el Sprint 5 el enlace pasará a enviarse por correo y dejará de devolverse a quien invita, lo que cierra el riesgo de usurpación de direcciones. Cualquier otro uso del contexto de organización sin membresía necesita un ADR nuevo.

### VD-038 — Alta de organizaciones por el operador de plataforma (VD-S1-04)

**Estado:** CONFIRMADA (el responsable aprobó la opción recomendada el 18-12-2026). Resuelve P-5. Detalle en [ADR-0008](./adr/0008-alta-de-organizaciones-por-el-operador.md).

**Contexto:** VD-023 fijó el flujo (el operador crea la organización e invita a su primer propietario o administrador, sin acceso a sus datos), pero faltaba el mecanismo: *seed* SQL, comando o administración interna.

**Decisión:**
- **API interna sin pantalla:** `POST /api/platform/organizations` (`tenants:create`) crea la organización ya `ACTIVE`; `POST /api/platform/organizations/{id}/first-admin-invitation` (`tenants:invite_first_admin`) invita a su primer `OWNER` o `ADMIN` mientras no tenga ninguno activo.
- **Autorización por permiso de plataforma** con la cuenta de la sesión; el permiso nunca concede acceso a datos de la organización.
- **Segunda excepción al contexto RLS sin membresía,** acotada a crear la organización y emitir o revocar su primera invitación, tras comprobar el permiso.
- Una nueva primera invitación revoca las que el operador emitió antes. Asignar el rol de operador sigue siendo tarea del rol dueño de la base de datos.

**Justificación:** usa los permisos `tenants:*` ya sembrados en la matriz v1, respeta las reglas del dominio y se puede demostrar desde Swagger UI sin adelantar una pantalla de administración.

**Consecuencias:** sin listado de organizaciones ni pantalla de operador hasta que una historia los necesite; las acciones del operador deberán auditarse cuando exista el módulo `audit` (P-16).

### VD-039 — Alcance del MVP frente al diseño de datos v1.0 (P-11)

**Estado:** CONFIRMADA (el responsable aprobó la recomendación el 18-12-2026). Resuelve P-11.

**Contexto:** el diseño de datos v1.0 (VD-030) describe una visión más amplia que el MVP confirmado: equipos de soporte, clientes y empresas externas, tipos, categorías y etiquetas de ticket, prioridad `URGENT`, visibilidad por equipo, códigos legibles por organización, relaciones entre tickets, transferencia de propiedad, *feature flags*, conversaciones persistentes del asistente y gobierno de datos. Hacía falta decidir cuál rige antes del Sprint 2.

**Decisión:**
- **Rige el MVP vigente:** VD-003 (alcance funcional), VD-012 (tickets: `NEW`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`; `LOW`, `MEDIUM`, `HIGH`; `Ticket`, `TicketComment`, `TicketAttachment`; asignación manual a agentes de la misma organización; comentarios `PUBLIC`/`INTERNAL`) y VD-015.
- **El diseño v1.0 queda como evolución posterior:** sigue siendo la referencia de nombres, convenciones y estructura (VD-030), pero sus entidades y opciones adicionales no se implementan sin una aprobación explícita, pieza a pieza.
- Cada historia sigue creando solo las tablas que necesita.

**Justificación:** el MVP vigente ya está planificado en historias y es más pequeño; las ampliaciones del v1.0 (tipos, categorías, equipos, `URGENT`…) pueden añadirse después con migraciones nuevas sin rehacer lo construido.

**Consecuencias:** el Sprint 2 se planifica con VD-012. Si más adelante se quiere una pieza del v1.0, se registra una decisión nueva y se añade a la historia que la necesite.

### VD-040 — Prioridad al crear un ticket

**Estado:** CONFIRMADA (el responsable lo aprobó el 21-12-2026, durante VD-S2-02).

**Contexto:** VD-012 define las prioridades `LOW`, `MEDIUM` y `HIGH`, y la matriz v1 (VD-036, ADR-0006) asigna a `tickets:update` el cambio de estado y de prioridad. Ninguna decisión decía si el cliente puede fijar la prioridad al crear su ticket.

**Decisión:** al crear un ticket, solo puede elegir la prioridad quien tiene `tickets:update` (`OWNER`, `ADMIN`, `AGENT`). Si un miembro sin ese permiso envía una prioridad, la API responde `403` y no crea el ticket. Sin prioridad, el ticket se crea con `MEDIUM`.

**Justificación:** mantiene en un único permiso quién decide la prioridad y evita que todos los clientes marquen sus solicitudes como `HIGH`. El personal la ajusta después con `tickets:update`.

**Consecuencias:** la matriz de permisos no cambia. El formulario de creación del cliente (VD-S2-06) no muestra la prioridad. Permitir que el cliente la elija exigiría una decisión nueva.

### VD-041 — Ciclo de vida de los tickets y asignación

**Estado:** CONFIRMADA (el responsable eligió la opción recomendada el 21-12-2026, durante VD-S2-03). Concreta la «máquina exacta de transiciones» que VD-012 dejaba para el Hito 2 y la parte de P-6 sobre reglas de transición.

**Contexto:** VD-012 fija los estados `NEW`, `IN_PROGRESS`, `RESOLVED` y `CLOSED`, pero no las transiciones. VD-036 ya establece que los clientes no resuelven ni cierran tickets.

**Decisión:**
- Transiciones permitidas: `NEW` → `IN_PROGRESS` o `RESOLVED`; `IN_PROGRESS` → `RESOLVED`; `RESOLVED` → `IN_PROGRESS` (reabrir) o `CLOSED`. `CLOSED` es final: un ticket cerrado no cambia de estado, de responsable ni de prioridad.
- Solo cambia el estado quien tiene `tickets:update` (`OWNER`, `ADMIN`, `AGENT`).
- Asignar (`tickets:assign`) solo cambia el responsable y no toca el estado. Solo se asigna a membresías `ACTIVE` con rol `AGENT`, `ADMIN` u `OWNER` de la misma organización (ADR-0006 §4, regla 3).
- Pedir el valor que el ticket ya tiene no cambia nada y responde con éxito, así que repetir una petición no tiene efectos.

**Justificación:** sigue el flujo de la demo (creado → atendido → resuelto → cerrado) y la regla del diseño v1.0 de que `RESOLVED` se reabre y `CLOSED` no. Separar la asignación del estado mantiene cada acción bajo un único permiso.

**Consecuencias:** una transición no permitida o un cambio sobre un ticket cerrado responde `409`. Los cambios bloquean la fila del ticket (`SELECT … FOR UPDATE`) para que dos peticiones simultáneas no se salten el ciclo de vida. Cerrar sin pasar por `RESOLVED` (spam, duplicados) o que el cliente reabra exigirían una decisión nueva.

### VD-042 — Comentarios en tickets cerrados y efecto sobre el estado

**Estado:** CONFIRMADA (el responsable eligió las opciones recomendadas el 21-12-2026, durante VD-S2-04).

**Contexto:** VD-041 congela el estado, el responsable y la prioridad de un ticket cerrado, pero no dice nada de los comentarios, ni de si comentar cambia el estado.

**Decisión:**
- En un ticket `CLOSED` nadie añade comentarios `PUBLIC` (`409`). El personal puede seguir añadiendo notas `INTERNAL` (seguimiento, referencias a otro ticket).
- Comentar nunca cambia el estado. Tampoco lo cambia la primera respuesta del agente ni la respuesta de un cliente a un ticket `RESOLVED`.

**Justificación:** el cliente no puede reabrir la conversación de un ticket cerrado, lo que es coherente con VD-041, y el personal conserva un lugar para anotar el seguimiento. Separar comentarios y estado mantiene cada acción bajo su propio permiso, igual que la asignación.

**Consecuencias:** las pantallas (VD-S2-06) ocultan la respuesta pública en los tickets cerrados. Si se quiere que una respuesta del cliente reabra un ticket `RESOLVED`, hará falta una decisión nueva.

### VD-043 — Almacenamiento de adjuntos (ADR-0009)

**Estado:** CONFIRMADA (el responsable aprobó el 21-12-2026 la propuesta de [ADR-0009](./adr/0009-almacenamiento-de-adjuntos.md)). Resuelve P-4 y, para el módulo `storage`, P-14.

**Contexto:** `VD-S2-05` necesita guardar adjuntos privados. El proveedor de almacenamiento (P-4) y el *hosting* (P-9) estaban pendientes, y el emulador local de S3 más habitual (MinIO) dejó de publicar imágenes en 2025.

**Decisión:**
- Los binarios se guardan en el sistema de archivos, detrás de la interfaz `ObjectStorage` de un módulo `storage` sin tablas ni dependencias. El adaptador compatible con S3 llegará con el *hosting* (P-9).
- Los metadatos van en `tickets.ticket_attachments`, con RLS. Las claves las genera el backend; nunca derivan del nombre del archivo.
- Un adjunto tiene la visibilidad de su comentario; un adjunto del ticket sin comentario es público y se permite al crear la solicitud. La descarga siempre pasa por el backend y se autoriza en cada petición.
- Límites: 10 MB por archivo, 5 por petición. Tipos: PDF, PNG, JPEG, WebP y texto plano UTF-8, comprobados por el contenido. La descarga se sirve siempre como adjunto.
- Un ticket cerrado solo admite adjuntos en notas internas (coherente con VD-042).

**Justificación y consecuencias:** véase ADR-0009. `tickets` pasa a depender de `storage` y `ApplicationModulesTests` espera siete módulos. RLS no protege el binario, solo su fila, y el despliegue necesitará disco persistente o el adaptador S3.

### VD-044 — Angular Aria, Angular CDK y Tailwind CSS en el frontend

**Estado:** CONFIRMADA (el responsable lo aprobó el 21-12-2026, al terminar VD-S2-06). Resuelve el pendiente de [VD-014](#vd-014--frontend-angular--typescript-sustituye-react) «decidir biblioteca de interfaz (o ninguna)» y cambia la regla de `AGENTS.md` §5 que pedía evitar frameworks de componentes.

**Contexto:** hasta VD-S2-06 el frontend no usa ninguna librería de interfaz. Los componentes, las pestañas, los menús y los selectores están hechos a mano, con unas 3.400 líneas de CSS propio sobre los tokens de marca. Los sprints 3 a 5 añadirán más pantallas (artículos, panel del asistente y dashboard).

**Decisión:**
- **Comportamiento y accesibilidad:** `@angular/aria` (directivas *headless*: Tabs, Menu, Listbox, Combobox, Toolbar, Grid, Tree y Accordion) y `@angular/cdk`, que Aria exige como dependencia y que aporta *overlay*, diálogos y utilidades de accesibilidad. Sus versiones siguen a las de Angular (22.3.x).
- **Estilos:** Tailwind CSS v4 (`tailwindcss` y `@tailwindcss/postcss`, solo en compilación). Su `@theme` apunta a las variables de [`brand-tokens.css`](../frontend/src/styles/brand-tokens.css), que siguen siendo la única fuente de colores, tipografía, espacios, radios y movimiento. El modo oscuro usa el mecanismo actual (`data-theme` y `prefers-color-scheme`).
- **Sin librerías de componentes con estilos** (Angular Material, PrimeNG, Spartan y similares) ni *plugins* o kits de Tailwind, salvo una decisión nueva.
- **Un solo sistema de estilos:** el CSS existente se migra a Tailwind por partes y sin cambio visual, comprobado con capturas antes y después. Al migrar un área se borra su CSS propio; no conviven los dos sistemas de forma indefinida.

**Justificación:** Angular Aria y el CDK son del equipo de Angular y no imponen aspecto, así que se mantienen la alternativa D (VD-031) y la marca. A cambio se gana accesibilidad probada (teclado, foco y roles ARIA) en las piezas que hoy se hacen a mano. Tailwind acelera las pantallas futuras y las hace más uniformes; además, es una herramienta muy extendida, lo que sirve al aprendizaje y al portafolio.

**Consecuencias:**
- Dos dependencias de ejecución (`@angular/aria`, `@angular/cdk`) y dos de compilación (`tailwindcss`, `@tailwindcss/postcss`), con la configuración de PostCSS de Angular. El *preflight* de Tailwind se integra con `base.css` para que no cambie ninguna vista.
- La migración y la adopción de Aria (pestañas del cuadro de respuesta, selector de responsable y menú de cuenta) son la tarea `VD-S2-08`, anterior a `VD-S2-07`. Al instalar, comprobar que las directivas que se usen son estables y vigilar los presupuestos de tamaño de `angular.json`.
- La regla de AGENTS.md §5 sobre `ui-ux-pro-max`, las animaciones de Emil Kowalski y la auditoría `web-design-guidelines` no cambia. Las animaciones siguen usando `transform` y `opacity` y respetan `prefers-reduced-motion`.
- La interfaz sigue sin ser autoridad sobre permisos (VD-017).

**Nota de implementación (22-12-2026, `VD-S2-08`):** no cambia la decisión; explica cómo se aplicó.
- Tailwind se carga sin *preflight*, solo con `theme.css` y `utilities.css`. `base.css` es el reset, en la capa `base`. El `@theme inline` de [`theme.css`](../frontend/src/styles/theme.css) borra los valores por defecto (`--*: initial`) y solo declara alias de los tokens de marca, así que una utilidad no puede salirse de la marca. El modo oscuro es la variante `dark` (`data-theme`, o `prefers-color-scheme` cuando no se ha elegido tema).
- Las piezas que se repiten en varias vistas (botones, campos, tablas, menús, insignias, mensajes del ticket…) son clases `vd-*` de la capa `components`, escritas con `@apply` en [`frontend/src/styles/components/`](../frontend/src/styles/components/). Es el patrón que documenta Tailwind para componentes reutilizables. La maquetación propia de una plantilla va en utilidades dentro de la plantilla. Ningún componente de Angular tiene ya CSS propio (`styles` o `styleUrl`).
- El cuadro de respuesta no usa `Tabs`, sino una barra `ngToolbar` con dos botones conmutables (`aria-pressed`). Las dos opciones escriben en la misma caja, así que no hay paneles que mostrar, y el patrón de pestañas exige un panel por pestaña. La barra da una sola parada de tabulación y movimiento con flechas.
- El responsable y la prioridad usan el componente propio `vd-select` ([`shared/select.ts`](../frontend/src/app/shared/select.ts)): `Combobox` y `Listbox` de Aria, con la lista colocada por el *overlay* del CDK (*popover* en línea, mismo ancho que el activador). El rol de una invitación sigue siendo un `<select>` nativo dentro de su campo con etiqueta flotante; no estaba en el alcance.
- El menú de cuenta y el de organización usan `Menu`, `MenuItem` y `MenuTrigger`. Las organizaciones siguen siendo enlaces reales.
- Para no superar el presupuesto inicial de `angular.json` (500 kB), el shell y sus páginas se cargan bajo demanda, como ya se hacía con los tickets.

### VD-045 — Gestión de documentos de la base de conocimientos

**Estado:** CONFIRMADA (el responsable eligió las tres opciones recomendadas el 22-12-2026, al empezar `VD-S3-02`).

**Contexto:** `VD-S3-02` pide crear artículos y subir PDF para quien tiene `knowledge:manage`. Faltaba decidir el tamaño máximo de un PDF (los adjuntos admiten 10 MB, VD-043), qué hacer al borrar un documento (`ObjectStorage` no sabía borrar, porque los adjuntos no se borran) y si el archivo de un PDF se puede reemplazar.

**Decisión:**
- **Tamaño:** un PDF de la base de conocimientos puede tener hasta 20 MB. El límite global de subida de Spring pasa a 20 MB; los adjuntos de tickets siguen limitados a 10 MB por su propia comprobación. El número de páginas se limitará al extraer el texto (`VD-S3-04`).
- **Borrado definitivo:** borrar un documento elimina su fila, sus fragmentos (en cascada) y su archivo. `ObjectStorage` gana `delete(key)`, que dentro de una transacción solo borra cuando esta se confirma (ADR-0009, actualización del 22-12-2026). Sin borrado lógico.
- **Reemplazo:** el archivo de un PDF se puede reemplazar. El documento conserva su id, su título, su visibilidad y su publicación, vuelve a «pendiente de indexar» y el archivo anterior se borra al confirmar.

**Justificación:** 20 MB cubre manuales normales sin disparar la memoria por petición (el archivo se lee entero para comprobar la firma y calcular el SHA-256). El borrado lógico añadiría un estado, filtros en todas las consultas y datos que purgar. Reemplazar conserva los enlaces y la publicación, y la entidad ya lo soportaba.

**Consecuencias:** `knowledge` depende de `storage` (P-14). Un archivo que no se pueda borrar tras confirmar queda huérfano, sin dar acceso a nada, igual que en ADR-0009. La auditoría de estas acciones sigue pendiente de P-16.

### VD-046 — Indexación asíncrona de documentos (ADR-0010)

**Estado:** CONFIRMADA (el responsable aprobó el 22-12-2026 todas las opciones recomendadas de [ADR-0010](./adr/0010-indexacion-asincrona-de-documentos.md)).

**Contexto:** `VD-S3-04` es el primer trabajo en segundo plano. Hay que guardar y reintentar trabajos sin *broker* (VD-028), encontrar trabajo pendiente sin contexto de organización ni `BYPASSRLS` (ADR-0003), y leer PDF hostiles con límites.

**Decisión:**
- Cola propia `knowledge.indexing_jobs`, una fila por documento, escrita en la misma transacción que el cambio (*outbox*) y reclamada con `FOR UPDATE SKIP LOCKED` por una tarea programada. **Sin RLS**, con solo identificadores y datos de planificación.
- Contrato `organizations.BackgroundOrganizationContext` para fijar el contexto de una organización activa en trabajos en segundo plano cuyo origen es una fila escrita por el backend: tercera excepción a la regla del contexto (AGENTS.md §6).
- Generación de indexación en el documento, para descartar resultados de procesos iniciados antes de un cambio.
- Apache PDFBox 3.0.8 con caché en archivo temporal; hasta 300 páginas, 1.000.000 de caracteres y 60 segundos; sin OCR; PDF cifrados rechazados.
- Reintentos solo de fallos transitorios: 3 intentos con esperas de 1, 5 y 30 minutos. Los fallos del archivo son permanentes.
- La fragmentación entra en `VD-S3-04`; los embeddings, en `VD-S3-05`.

**Justificación y consecuencias:** véase ADR-0010.

### VD-047 — Proveedores de IA gratuitos y pgvector (ADR-0011)

**Estado:** CONFIRMADA (el responsable aprobó el 22-12-2026 las opciones recomendadas de [ADR-0011](./adr/0011-embeddings-modelos-de-ia-y-pgvector.md), salvo la IA, que será toda gratuita).

**Contexto:** `VD-S3-05` necesita los embeddings (P-2) y pgvector (P-15). El proyecto se financia solo, así que la IA tiene que ser gratuita o muy barata.

**Decisión:**
- **IA gratuita, hasta que el responsable diga lo contrario:**
  - embeddings con Google Gemini `gemini-embedding-001` en el nivel gratuito, con 768 dimensiones;
  - chat del Sprint 4 con un modelo Gemini Flash gratuito; el modelo concreto y los límites se fijan en `VD-S4-01`;
  - un proyecto de Google sin cuenta de facturación, que no puede generar cargos;
  - clave en `GEMINI_API_KEY`, nunca en el repositorio.
- **Solo datos de demostración:** en el nivel gratuito, Google puede usar y revisar el contenido. Con datos reales hará falta una decisión nueva.
- **Spring AI 2.1** (sobre Boot 4.2), usando solo `EmbeddingModel`; sin el `PgVectorStore` de Spring AI.
- **Vectores en `knowledge.knowledge_chunk_embeddings`:**
  - RLS forzado;
  - clave compuesta hacia `knowledge_chunks` con borrado en cascada;
  - índice HNSW por coseno;
  - acceso con `JdbcTemplate`.
- **Base de datos:** PostgreSQL 17 con pgvector 0.8.7.
  - Imagen fija `pgvector/pgvector:0.8.7-pg17-bookworm` en Compose y Testcontainers.
  - La extensión la crea el superusuario en el script de initdb.
  - Se recrea el volumen local.
- **Indexación:** `INDEXED` incluye los embeddings. Una cuota agotada (429) se trata como fallo transitorio. Sin clave no se reclaman trabajos.

**Justificación y consecuencias:** véase ADR-0011.

### VD-048 — Fragmentos al modificar, despublicar y retirar documentos (VD-S3-06)

**Estado:** CONFIRMADA (el responsable eligió el 22-12-2026 las dos opciones recomendadas).

**Contexto:** el plan de `VD-S3-06` decía «eliminación segura de fragmentos al eliminar o despublicar». Había que decidir dos cosas: si despublicar borra los fragmentos, y qué pasa con los fragmentos del contenido anterior mientras el documento se vuelve a indexar.

**Decisión:**
- **Cambio de título, texto o archivo:** los fragmentos del contenido anterior, y con ellos sus vectores, se borran en la misma transacción que el cambio. El documento no se puede encontrar hasta que termina la nueva indexación.
- **Despublicar o hacer interno:** los fragmentos se conservan. La búsqueda vectorial (`ChunkSearch`, la única vía para consultar los vectores) solo devuelve fragmentos que cumplen todo esto:
  - son de la organización autorizada con `OrganizationAccess`;
  - su documento está publicado; ni siquiera quien gestiona la biblioteca encuentra borradores;
  - su documento está compartido con clientes, salvo para quien lee documentos internos;
  - su vector es del modelo de embeddings actual.
- **Volver a indexar sin cambios** conserva los fragmentos, que siguen correspondiendo al contenido, hasta que la nueva ejecución los reemplaza.
- **Borrar el documento** elimina fragmentos y vectores en cascada (VD-045).

**Justificación:**
- Nunca queda contenido obsoleto consultable, ni siquiera si la nueva indexación falla.
- Republicar es instantáneo y no gasta cuota gratuita de embeddings (VD-047).
- El filtro por publicación y visibilidad antes de construir el contexto hacía falta de todos modos (AGENTS.md §8).

**Consecuencias:**
- El texto de `VD-S3-06` en el plan se lee con esta decisión: «retirar» un documento borrado elimina sus fragmentos; uno despublicado los conserva, pero no se pueden consultar.
- El estado de indexación no es un filtro de la búsqueda: los fragmentos que existen siempre son del contenido actual.
- `ChunkSearch` es interno de `knowledge`, sin API HTTP, y ningún controlador puede depender de él (`ApplicationModulesTests`). En el Sprint 4, `assistant` lo usará mediante un contrato público (`VD-S4-02`), que también calculará el vector de la pregunta.

### VD-049 — Interfaz en inglés y español (ADR-0012)

**Estado:** CONFIRMADA (el responsable aprobó el 23-12-2026 todas las opciones recomendadas de [ADR-0012](./adr/0012-idiomas-de-la-interfaz.md)).

**Contexto:** la interfaz solo está en inglés, con unos 400 textos en las plantillas. El idioma no estaba en el MVP (VD-039). Cada sprint añade vistas, y los correos del Sprint 5 necesitarán un idioma.

**Decisión:**
- **Idiomas:** inglés (idioma de origen, el del código) y español, solo en la interfaz. No se traducen el contenido de las personas ni los mensajes del backend.
- **Mecanismo:** `@angular/localize`, el paquete oficial de Angular. Las traducciones se cargan antes de arrancar la aplicación y cambiar de idioma recarga la página. Las escribe el equipo en `src/locale/messages.es.json`, sin API ni servicio de traducción.
- **Preferencia:** en el navegador (`localStorage`, como el tema). Por defecto, el idioma del navegador; el español usa los formatos de `es-CO`.
- **Planificación:** historia `VD-S4-09` (P1, FE), antes de `VD-S4-08`.

**Justificación:**
- Es oficial y estable, y no añade librerías de terceros (VD-044).
- Las pruebas existentes siguen en inglés.
- El idioma tiene que conocerse antes de arrancar, así que la copia en el navegador hace falta igualmente. Llevarlo a la cuenta se decide cuando el backend escriba textos (Sprint 5, P-3).

**Consecuencias:**
- Todo texto nuevo de la interfaz se marca y se traduce en la misma historia (AGENTS.md §5).
- Un mensaje del servidor sin equivalente en el frontend puede verse en inglés.
- Cambiar de idioma recarga la página.

### VD-050 — Modelo de chat, límites y registros del asistente (ADR-0013)

**Estado:** CONFIRMADA (el responsable aprobó el 23-12-2026 todas las opciones recomendadas de [ADR-0013](./adr/0013-modelo-de-chat-limites-y-registros-del-asistente.md)). **SUSTITUIDA PARCIALMENTE** el 24-12-2026 por [VD-051](#vd-051--conversación-del-asistente-seguimiento-y-respuestas-sin-fuentes-adr-0014): el punto «Conversación» y la regla de no llamar al modelo sin fragmentos. El resto sigue vigente; texto original conservado.

**Contexto:** VD-047 eligió un Gemini Flash gratuito para el chat y dejó para `VD-S4-01` el modelo, los límites y los datos registrados. Google no publica las cuotas gratuitas de los modelos Flash.

**Decisión:**
- **Modelo:** `gemini-3.5-flash-lite` (propiedad `vernudesk.assistant.chat.model`), en el mismo proyecto sin facturación y con la misma `GEMINI_API_KEY`. `temperature` 0,2, razonamiento `MINIMAL`, 1.024 tokens de salida, sin herramientas ni búsqueda en Google. Sin clave, el asistente responde que no está disponible.
- **Conversación:** una pregunta, una respuesta, sin historial enviado ni guardado.
- **Límites:** pregunta de 1.000 caracteres, 5 fragmentos, 30 s de espera y sin reintentos; 20 preguntas al día por cuenta y organización y 100 por organización; tope global del 80 % de la cuota del proyecto (provisional: 10 por minuto y 400 por día). Contadores en memoria, reiniciados a medianoche del Pacífico. Límite propio: 429; fallo del proveedor: 503. Nunca un modelo de pago.
- **Qué sale:** instrucciones, pregunta y fragmentos autorizados con su título; nunca nombres, correos, roles ni identificadores.
- **Registros:** una línea por pregunta (organización, rol, resultado, modelo, fragmentos, tokens y latencias) y métricas Micrometer; nunca el texto, la cuenta ni la clave. La auditoría sigue en P-16.

**Justificación:** es estable y gratuito, la prueba real respondió en menos de un segundo con esta configuración, y `gemini-3.8-flash` no respondió (tiempo agotado y 503). Una pregunta por respuesta ahorra cuota y evita guardar conversaciones (VD-039).

**Consecuencias:**
- El asistente puede quedarse sin servicio si la cuota gratuita se agota; ampliarla exige una decisión nueva.
- Reiniciar el backend pone a cero los contadores; con varias instancias (P-9) se revisa.
- El tope global se ajusta al leer el panel de límites de AI Studio.

### VD-051 — Conversación del asistente: seguimiento y respuestas sin fuentes (ADR-0014)

**Estado:** CONFIRMADA; **SUSTITUIDA PARCIALMENTE** por VD-052 el 24-12-2026 (el campo `history` y «no se guarda nada en el servidor») y por [VD-053](#vd-053--la-búsqueda-de-un-seguimiento-usa-la-última-pregunta-que-no-fue-conversación) el mismo día (la segunda búsqueda usa la última pregunta que no fue `CONVERSATION`, no la anterior). El responsable aprobó el 24-12-2026 todas las opciones recomendadas de [ADR-0014](./adr/0014-conversacion-del-asistente.md): «sí a todo lo recomendado, prepara los prototipos»). Sustituye el punto «Conversación» de VD-050 y la regla «sin fragmentos no se llama al modelo» de `VD-S4-04` y `VD-S4-06`. La forma del hilo en el panel queda pendiente de elegir entre dos prototipos ([`design/assistant-thread/`](./design/assistant-thread/index.html)).

**Contexto:** el responsable pidió que el asistente responda también a saludos y que cada mensaje no empiece una conversación nueva. Las mediciones con Gemini real (ADR-0014) muestran que los saludos quedan lejos de cualquier fragmento (0,44 a 0,53) y que un seguimiento como «¿y eso cuánto tarda?» solo encuentra su artículo si se busca junto a la pregunta anterior (0,467 sola, 0,238 unida), pero que esa búsqueda unida falla al cambiar de tema.

**Decisión:**
- **Historial en el navegador:** la petición lleva, opcionalmente, `history`: como máximo los últimos 4 turnos terminados y 6.000 caracteres, sin fuentes y sin las citas `[n]`. El servidor recorta lo que sobre empezando por el más antiguo y lo envía al modelo en su propio elemento, escapado y tratado como contexto no confiable. No se guarda nada en el servidor.
- **Recuperación con dos búsquedas cuando hay historial:** la pregunta sola y unida a la anterior. De cada fragmento cuenta su menor distancia, se aplica el umbral y se envían los 5 más cercanos. Sin historial, una búsqueda, como hasta ahora.
- **El modelo se llama siempre**, también sin fragmentos. Puede responder con citas, con `NO_EVIDENCE` o con una respuesta de conversación que empieza con una marca fija. Esa respuesta no afirma nada del producto, mide como máximo unos 400 caracteres y se devuelve con el resultado nuevo `CONVERSATION`, sin fuentes. Una respuesta sin citas ni marca sigue descartándose.
- **Límites sin cambios:** la pregunta cuenta antes de buscar; siguen los topes de VD-050.
- **Registro:** campo `historyTurns` con el número de turnos recibidos y resultado `CONVERSATION`; nunca su contenido.

**Justificación:**
- El servidor sigue sin estado y no hace falta la pieza de conversaciones guardadas del diseño v1.0 (VD-039).
- El historial no da acceso a nada: la autorización y la recuperación salen de la membresía.
- Las dos búsquedas resuelven los seguimientos sin perder los cambios de tema y no gastan cuota de chat.
- Llamar al modelo es más natural y flexible que unas frases fijas.

**Consecuencias:**
- Cada pregunta autorizada gasta una llamada al chat; el tope diario se alcanzará antes.
- Las preguntas con historial hacen dos peticiones de embeddings.
- La protección contra respuestas inventadas depende también de que el modelo respete la marca y de la longitud máxima. Las pruebas automáticas comprueban lo que hace el servidor con un modelo falso.
- Contrato compatible: `history` es opcional y `outcome` gana `CONVERSATION`.

### VD-052 — Historial de conversaciones del asistente (ADR-0015)

**Estado:** CONFIRMADA (el responsable aprobó el 24-12-2026 todas las opciones recomendadas de [ADR-0015](./adr/0015-historial-de-conversaciones-del-asistente.md): «sí a todo lo recomendado, prepara los prototipos»). Aprueba, según VD-039, una versión mínima de la pieza de conversaciones guardadas del diseño de datos v1.0. Sustituye en parte VD-051: el campo `history` de la petición y la regla «no se guarda nada en el servidor». El 24-12-2026 el responsable eligió la lista dentro del panel (prototipo A de [`design/assistant-history/`](./design/assistant-history/index.html)) y hacerlo antes del correo: «la lista dentro del panel, antes del correo, impleméntala». **Implementada** en `VD-S5-13` el mismo día, con la purga en forma provisional (ver «Nota de implementación»).

**Contexto:** desde VD-S5-12 la conversación se pierde al recargar, cambiar de organización o empezar otra. El responsable preguntó dónde ver el historial y pidió una propuesta.

**Decisión:**
- **Conversaciones en PostgreSQL, versión mínima:** esquema `assistant` con `conversations` y `conversation_turns`, con RLS por organización y claves foráneas compuestas (migración `V11`).
- **Solo las lee su autor, en esa membresía** (`membership_id`). El filtro va en cada consulta y se prueba con casos negativos; no hay RLS por autor.
- **Audiencia guardada:** una conversación creada como personal no se muestra si su autor ahora es cliente.
- **Fuentes:** se guardan referencias y se resuelven al abrir, con los permisos de ese momento. Una fuente que ya no está publicada o visible aparece como no disponible.
- **Retención:** 30 días desde el último mensaje, 50 conversaciones por membresía y 100 turnos por conversación; borrado físico de una o de todas.
- **Purga diaria por organización activa** con `BackgroundOrganizationContext`, ampliando la excepción de ADR-0010.
- **Reanudar con `conversationId`:** el servidor lee los últimos 4 turnos de la base de datos; se retira `history`.
- **Permisos:** `assistant:use`; la matriz v1 no cambia.
- **Panel:** dos prototipos antes de construir.

**Justificación:**
- Historial entre sesiones y dispositivos con lo mínimo del diseño v1.0.
- Privado por defecto y sin trasladar nada entre membresías ni organizaciones.
- La retención acotada y el borrado físico reducen los datos conservados.
- El historial que llega al modelo deja de depender del navegador.

**Consecuencias:**
- VernuDesk guarda contenido escrito por las personas; sigue la regla de usar solo datos de demostración (VD-047).
- Esquema, migración, trabajo de purga, métodos nuevos en los contratos públicos de `knowledge` y `organizations`, y una vista nueva en el panel.
- AGENTS.md §6 tendrá que recoger la ampliación de la excepción de ADR-0010 al implementarlo.

**Nota de implementación (24-12-2026, conflicto señalado al responsable):** la purga diaria por organización activa no se puede construir tal como se aprobó. La RLS de `organizations.organizations` solo deja ver la organización fijada en el contexto o aquellas de las que la cuenta actual es miembro, así que el backend no puede listar las organizaciones activas sin una función nueva que salte la RLS. Eso sería otra excepción, y no estaba aprobada. Hasta que el responsable decida (P-18), se aplica una solución **provisional y reversible** que no amplía ninguna excepción:
- todas las lecturas ignoran las conversaciones cuyo último mensaje tiene más de 30 días;
- cuando un miembro usa el historial o pregunta, el backend borra las conversaciones caducadas de esa organización, como mucho una vez al día por organización e instancia, con el contexto de la organización ya autorizada.

Queda un hueco: si nadie de una organización vuelve a usar el asistente, sus conversaciones caducadas siguen guardadas, aunque nunca se muestran. No se creó ningún método nuevo en `organizations`, y AGENTS.md §6 no cambia.

### VD-053 — La búsqueda de un seguimiento usa la última pregunta que no fue conversación

**Estado:** CONFIRMADA e implementada el 24-12-2026. El responsable aprobó la propuesta de la validación de `VD-S5-13`: «sí, aplica el cambio de los seguimientos». Sustituye en parte VD-051: la segunda búsqueda ya no une la pregunta nueva con la **anterior**, sino con la última que no fue `CONVERSATION`.

**Contexto:** al validar el historial con Gemini real, se reanudó una conversación que terminaba en «¡Muchas gracias!» y se preguntó «¿Y si tengo un plan anual?». La segunda búsqueda unió las dos frases, así que el fragmento más cercano quedó a 0,329 y el modelo respondió `NO_EVIDENCE`. El mismo seguimiento justo después de la pregunta sobre reembolsos encontraba el artículo a 0,167. Con el historial esto es más frecuente, porque una conversación guardada suele terminar con un agradecimiento.

**Decisión:**
- Con historial, la segunda búsqueda une la pregunta nueva a la pregunta del turno más reciente cuyo resultado no fue `CONVERSATION` (`ANSWERED` o `NO_EVIDENCE`). Solo cuenta lo que se envía al modelo: como mucho 4 turnos y 6.000 caracteres.
- Si todos esos turnos fueron conversación, no hay tema que seguir: se hace solo la búsqueda de la pregunta sola.
- Lo demás de VD-051 y VD-052 no cambia. El modelo sigue recibiendo todos los turnos, también los de conversación.

**Justificación:** un saludo o un agradecimiento no nombra ningún tema, y unirlo a la pregunta solo aleja la búsqueda de lo que el seguimiento retoma. El resultado ya se guarda en cada turno (`assistant.conversation_turns.outcome`), así que no hace falta migración ni llamada nueva.

**Consecuencias:**
- Una búsqueda de embeddings menos cuando el historial solo tiene conversación.
- `ConversationHistory.Turn` lleva si el turno fue conversación.
- Comprobado con Gemini real: pregunta, «¡Muchas gracias!» y «¿Y si tengo un plan anual?» dan `ANSWERED` a 0,167 con el artículo de reembolsos.

## 7. Entidades principales acordadas conceptualmente

> **No equivale al esquema físico definitivo.** No crear tablas ajenas al MVP ni asumir un DDL no aprobado. El detalle de tablas, columnas y restricciones de referencia está en [`database/DATA_DICTIONARY.md`](./database/DATA_DICTIONARY.md) (VD-030); para Sprint 1 se añaden los conceptos de catálogo RBAC (VD-022) y roles de plataforma (VD-023).

| Módulo | Entidades / conceptos |
|---|---|
| `identity` | `User` |
| `organizations` | `Organization`, `OrganizationMembership`, `OrganizationInvitation` |
| `tickets` | `Ticket`, `TicketComment`, `TicketAttachment` |
| `knowledge` | `KnowledgeDocument`, `DocumentChunk` |
| `assistant` | Servicio de RAG; `Conversation` y `ConversationTurn` desde VD-052 (versión mínima, solo para su autor, 30 días) |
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
| Sobreingeniería | Un despliegue, nueve módulos creados solo cuando los necesite una historia (VD-024), ninguna plataforma adicional sin justificación |
| Costos de IA | Límites de entrada, tamaño de archivo, consultas y uso por organización |
| Riesgo de marca | VernuDesk provisional; no confundir nombre interno con registro comercial |
| RLS ineficaz por rol privilegiado | Rol de aplicación sin `SUPERUSER`/`BYPASSRLS`; pruebas de RLS con ese rol (VD-025) |
| Fuga de contexto de tenant entre conexiones del pool | `set_config(..., true)` por transacción; prueba de que el contexto no persiste |
| Ampliación de alcance por el catálogo de 99 tablas | Implementar solo las tablas de cada historia; confirmar alcance MVP (P-11) |

---

## 9. Decisiones abiertas: NO inventar respuestas

| ID | Decisión pendiente | Bloquea |
|---|---|---|
| P-1 | **Autenticación web definitiva:** **RESUELTO** el 09-12-2026 por VD-033 (sesión de servidor con cookie y CSRF; ADR-0005). Siguen pendientes las sesiones persistentes y los dispositivos del diseño de datos (P-11). | VD-S1-05 |
| P-2 | **Proveedor LLM/embeddings:** **RESUELTO** el 22-12-2026 por VD-047 (ADR-0011): niveles gratuitos de Google Gemini para embeddings (`gemini-embedding-001`, 768 dimensiones) y chat (Flash). El modelo Flash concreto y los límites por organización se fijan en `VD-S4-01`: **fijados el 23-12-2026 por VD-050** (ADR-0013), `gemini-3.5-flash-lite`. | Sprint 3–4 |
| P-3 | **Proveedor de correo:** entrada vía webhook, salida, direcciones por empresa y manejo de remitentes desconocidos. | Sprint 5 |
| P-4 | **Proveedor de almacenamiento de objetos:** local/S3 compatible, límites y protección de archivos. **RESUELTO (VD-043, 21-12-2026):** [ADR-0009](./adr/0009-almacenamiento-de-adjuntos.md). | VD-S2-05 |
| P-5 | **Alta de organizaciones:** el flujo quedó decidido en VD-023 (el operador crea la organización e invita al primer propietario o administrador); falta el mecanismo concreto (seed, CLI o administración interna). **RESUELTO (VD-038)** el 18-12-2026: API interna del operador sin pantalla ([ADR-0008](./adr/0008-alta-de-organizaciones-por-el-operador.md)). | VD-S1-04 |
| P-6 | **Esquema de BD final:** la referencia es VD-030; faltan DDL, tipos, índices definitivos y reglas precisas de transición de tickets (**resueltas por VD-041** el 21-12-2026). | Cada historia con persistencia |
| P-7 | **Contratos REST definitivos:** payloads, paginación, errores, DTOs y estrategia de versionado. | VD-S1-06 en adelante |
| P-8 | **Configuración Angular restante:** biblioteca de UI (o ninguna), manejo de estado y estrategia de pruebas más allá de las generadas. Angular 22.3.0 y Node 24.20.0 ya están fijados (ADR-0002). | VD-S1-09 |
| P-9 | **Despliegue de demo:** proveedor, dominios, certificados, sesiones y observabilidad. | Sprint 6 |
| P-10 | **Registro de marca:** investigación final de VernuDesk/VERNU y similares antes de uso público comercial. | Uso comercial |
| P-11 | **RESUELTO (VD-039)** el 18-12-2026: rige el MVP vigente; el diseño v1.0 queda como evolución posterior. **Alcance MVP del diseño de datos v1.0:** qué entidades del catálogo (equipos, clientes/empresas externas, tipos/categorías/etiquetas de ticket, `URGENT`, `TEAM_RESTRICTED`, transferencia de propiedad, feature flags, conversaciones persistentes, gobierno de datos…) entran en el MVP y cuáles sustituyen a VD-003, VD-012 y VD-015. | Sprints 1–5 (planificación) |
| P-12 | **Ubicación y nombre del esquema RBAC:** `authorization` es palabra reservada en PostgreSQL; decidir nombre (por ejemplo `access`) o integrar las tablas en `identity`/`organizations`, y qué módulo las posee. **RESUELTO (VD-036):** esquema `organizations`, módulo `organizations` ([ADR-0006](./adr/0006-catalogo-rbac-y-matriz-de-permisos.md)). | VD-S1-03 |
| P-13 | **Matriz de permisos versionada** por rol organizacional y de plataforma. **RESUELTO (VD-036):** matriz v1 en [ADR-0006](./adr/0006-catalogo-rbac-y-matriz-de-permisos.md), sembrada por `V5__rbac_catalog.sql`. | VD-S1-07, VD-S1-03 |
| P-14 | **Dependencias permitidas** de `audit`, `governance` y `storage` respecto de los demás módulos. **`storage` resuelto (VD-043):** no depende de ningún módulo; `tickets` y, desde VD-045, `knowledge` dependen de él. | Creación de esos módulos |
| P-15 | **Generación de UUID v7:** resuelto provisionalmente con `public.uuid_generate_v7()` (ADR-0003). Sigue pendiente fijar la versión definitiva de PostgreSQL y pgvector. **RESUELTO** el 22-12-2026 por VD-047: PostgreSQL 17 con pgvector 0.8.7 y `uuid_generate_v7()` para el MVP; PostgreSQL 18 y `uuidv7()` se revisan con el hosting (P-9). | Sprint 3 (pgvector) |
| P-16 | **Planificación de auditoría (VD-029):** sprint y alcance mínimo del módulo `audit` (por ejemplo, invitaciones y cambios de rol en Sprint 1). | Sprint 1 o posterior |
| P-17 | **Descripción de la alternativa D del Application Shell:** incorporar al repositorio el diseño aprobado. **RESUELTO** el 18-12-2026: dirección «Canvas» con el cambio pedido, en [`design/shell/direction-approved.md`](./design/shell/direction-approved.md). | VD-S1-10 |
| P-18 | **Purga de las conversaciones caducadas del asistente en organizaciones sin uso** (VD-052, ADR-0015 §6). La purga diaria aprobada (6.A) necesita listar las organizaciones activas, y la RLS de `organizations.organizations` no lo permite. Hoy la purga es perezosa: se hace cuando alguien de la organización usa el asistente. Opciones: (a) una función `SECURITY DEFINER` del dueño que devuelva solo los identificadores de las organizaciones activas, como excepción nueva en un ADR; (b) la tabla sin RLS de 6.B, con identificadores y fechas de caducidad; (c) dejar la purga perezosa hasta el despliegue. | Sprint 6 (endurecimiento) o antes de usar datos reales |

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

### ADR recomendados a partir de la v0.3

Las decisiones VD-022 (RBAC), VD-025 (RLS y roles de BD), VD-026 (esquemas por dominio) y VD-027 (UUID v7) tienen alcance arquitectónico suficiente para un ADR. El paquete `docs/database/adr/` ya contiene ADR-001 a ADR-006 con estas decisiones, pero con una numeración distinta de `docs/adr/NNNN-…`. Recomendación: consolidarlos en `docs/adr/` o referenciarlos explícitamente desde allí, sin duplicar contenido.

**Creado:** [ADR-0003 — Roles de base de datos, contexto de organización y RLS](./adr/0003-roles-de-base-de-datos-y-rls.md) (implementación de VD-025 a VD-027 en `VD-S1-01`).

**Aceptado:** [ADR-0004 — Modelo de identidad, organizaciones, membresías e invitaciones](./adr/0004-modelo-de-identidad-y-organizaciones.md) (`VD-S1-02`): rol provisional como código con `CHECK` hasta el catálogo RBAC, propietario derivado de la membresía y contexto de usuario de solo lectura para RLS.

**Aceptado:** [ADR-0005 — Autenticación web con sesión de servidor, cookie y CSRF](./adr/0005-autenticacion-web-con-sesion-y-csrf.md) (VD-033, `VD-S1-05`). Pendiente: ADR de RBAC (VD-022) con VD-S1-03.

**Aceptado:** [ADR-0006 — Catálogo RBAC y matriz de permisos v1](./adr/0006-catalogo-rbac-y-matriz-de-permisos.md) (VD-036, `VD-S1-03`).

**Instrucción operativa:** los Sprints 0 a 4 están cerrados. Continuar con el Sprint 5 según [`../CURRENT_SPRINT.md`](../CURRENT_SPRINT.md): primero proponer el ADR del proveedor de correo (`VD-S5-01`, P-3) con opciones gratuitas o muy baratas, sin decidirlo por cuenta propia. Solo niveles gratuitos de IA; un modelo de pago exige una decisión nueva del responsable.
