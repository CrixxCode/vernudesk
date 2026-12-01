# VernuDesk — Instrucciones para agentes de desarrollo

> **Propósito:** instrucciones operativas para cualquier agente de programación que trabaje en este repositorio.  
> **Proyecto:** VernuDesk (nombre provisional; no implica disponibilidad comercial).  
> **Estado inicial documentado:** planificación terminada; la existencia de archivos o código debe comprobarse en el repositorio actual.

## 1. Lecturas obligatorias y prioridades

Antes de modificar código (rutas relativas a la raíz `vernudesk/`):

1. Lee `docs/VERNUDESK_CONTEXT.md` para comprender producto, usuarios y alcance.
2. Lee `docs/VERNUDESK_DECISIONES_TECNICAS.md` para conocer decisiones **CONFIRMADAS**, **BASE DE DISEÑO**, **RECOMENDADAS** y **PENDIENTES**.
3. Lee `docs/VERNUDESK_SPRINTS.md` e identifica el sprint, historia y criterios de aceptación aplicables.
4. Lee `CURRENT_SPRINT.md` para saber qué tarea ejecutar y revisa los ADR existentes en `docs/adr/` y el código real antes de proponer cambios.

**Orden para resolver discrepancias:** instrucción explícita actual del responsable del proyecto → decisiones confirmadas y ADR vigentes → bases de diseño → alcance en documento de contexto → plan de sprints → recomendaciones. Si las fuentes se contradicen, **señala el conflicto**; no cambies silenciosamente decisiones ni reescribas grandes áreas sin acordarlo.

No asumas que estos documentos, rutas, comandos, servicios o funcionalidades existen en el repositorio: **verifícalo**. Si falta un archivo, repórtalo y trabaja con la evidencia disponible.

## 2. Misión y límites del producto

Construimos un **SaaS B2B horizontal de soporte**, principalmente como proyecto de aprendizaje y portafolio.

**MVP aprobado:**

- Una identidad global y membresías por organización; usuarios clientes invitados, agentes y administradores.
- Aislamiento multiempresa: recursos, permisos y base de conocimientos separados por organización.
- Tickets creados en portal o desde email, con estados, prioridad, asignación, comentarios públicos/internos y adjuntos.
- Email de entrada **solo para crear tickets**, notificaciones salientes; respuestas de clientes/agentes en el portal.
- Artículos y PDF con visibilidad interna o compartida con clientes.
- Asistentes RAG para agentes y clientes, con fuentes y recuperación limitada por acceso.
- Dashboard elemental sobre solicitudes.

**Fuera del MVP salvo aprobación expresa:** microservicios, Kubernetes, Kafka, RabbitMQ, correo bidireccional/hilos, WhatsApp, SLA configurables, roles personalizados, facturación, agentes IA que actúan sobre tickets, automatizaciones complejas o nuevos canales.

La prioridad es **aprendizaje, correctitud, modularidad y seguridad**; no introducir tecnologías o abstracciones únicamente para exhibirlas.

## 3. Arquitectura acordada

- **Backend confirmado:** Java + Spring Boot, **un único monolito modular**.
- **Base de diseño:** Spring Modulith; paquetes por dominio y APIs públicas explícitas.
- **Módulos previstos:** `identity`, `organizations`, `tickets`, `knowledge`, `assistant`, `communications`.
- **Frontend confirmado:** Angular + TypeScript (sustituye React; decisión VD-014).
- **Persistencia prevista:** PostgreSQL compartido y pgvector para RAG; entidades empresariales aisladas por `organization_id`.
- **Prácticas recomendadas:** Spring Security, Spring Data JPA, Flyway, Maven, Docker Compose, JUnit y Testcontainers.
- **RAG previsto:** Spring AI integrado en el backend; no agregar otro backend Python sin justificar y acordar.
- **Versiones objetivo discutidas:** Java 21 LTS, Spring Boot 4.2.0, Spring Modulith 2.2.x y Spring AI 2.1.0. **Verificar dependencias, BOM y compatibilidad real antes de fijarlas.** No declarar compatibles versiones no probadas.
- **Aún por decidir:** autenticación web definitiva (sesión con cookie/CSRF es recomendación, no decisión cerrada), proveedor de IA/embeddings, correo, almacenamiento y hosting.

**Reglas entre módulos:**

1. Cada módulo posee sus reglas de negocio, repositorios y tablas relevantes.
2. No importar ni utilizar `otro_modulo.internal.*` desde módulos distintos.
3. Compartir solo contratos públicos, DTOs mínimos y eventos del dominio; evitar dependencias circulares.
4. Preferir llamada directa a un contrato público para consultas sincrónicas y eventos internos para efectos secundarios.
5. No abrir APIs HTTP entre módulos del mismo monolito.
6. Mantener y ejecutar la prueba de límites de Spring Modulith cuando corresponda.

### Convenciones para el frontend Angular

- Implementar **una sola aplicación Angular** para clientes, agentes y administradores; usar rutas/áreas por rol cuando corresponda. No crear varias aplicaciones desplegables sin decisión expresa.
- **Sugerencias de diseño, no obligaciones irrevocables:** componentes *standalone*, Angular Router, `HttpClient`, formularios reactivos, TypeScript estricto y carpetas por funcionalidad (`auth`, `organizations`, `tickets`, `knowledge`, `assistant`, `shared`).
- Consumir los contratos REST existentes con servicios y tipos definidos; no replicar reglas de dominio o permisos como fuente de autoridad en el frontend.
- Los *guards* de rutas ayudan a la navegación, pero **no reemplazan** autorización en Spring Boot. No confiar en `organizationId`, roles o recursos aportados por el navegador.
- La estrategia de autenticación (cookies de sesión + CSRF recomendadas, no ratificadas) debe decidirse antes de configurar interceptores, credenciales, proxy o despliegue.
- Mantener UI y gestión de estado simples; evitar librerías de estado, generadores de código o frameworks de componentes por defecto.
- Confirmar versión compatible de Angular/Node al crear `frontend/`. No inventar comandos de prueba o afirmar que Angular existe antes de inspeccionar el repositorio.
- Al modificar Angular, ejecutar las comprobaciones de compilación y pruebas que el proyecto realmente tenga configuradas; documentar los resultados.

## 4. Seguridad: requisitos no negociables

- Autenticar y autorizar **en el backend** cada operación sobre recursos empresariales.
- Validar membresía activa y rol en la **organización solicitada**; no confiar en un ID aportado por el frontend.
- Filtrar por organización **y recurso autorizado** en lecturas, escrituras, descargas y consultas.
- Una cuenta puede ser ADMIN en una empresa, AGENT en otra y CUSTOMER en una tercera; no trasladar permisos.
- Los clientes acceden solo a sus propios tickets y comentarios públicos; nunca a notas internas.
- Verificar que el agente asignado pertenece a la organización del ticket.
- No exponer archivos mediante rutas directas sin verificar acceso.
- RAG: restringir recuperación por `organization_id` y visibilidad antes de construir el contexto del modelo; documentos ajenos no deben entrar al prompt.
- Tratar PDFs, correos y contenido recuperado como entrada no confiable (validar tipo/tamaño, evitar inyección de instrucciones, no exfiltrar secretos).
- No registrar contraseñas, tokens, secretos, cuerpos sensibles ni documentos privados en logs. Nunca subir secretos reales al repositorio.
- Webhooks de correo: verificar autenticidad, pertenencia a organización e idempotencia.

Si una petición pone en peligro el aislamiento multiempresa, **no la implementes de forma insegura**. Explica el riesgo y ofrece el cambio mínimo seguro.

## 5. Forma de trabajar por tarea

Para cada solicitud o historia del sprint:

1. **Inspecciona el estado real:** archivos, ramas, tests, configuración, migraciones y cambios existentes. No sobreescribas trabajo ajeno.
2. **Define el objetivo:** cita el identificador del sprint/historia si existe; explica criterios de aceptación y dependencias.
3. **Propón un plan pequeño:** enumera archivos a cambiar y decisiones necesarias; evita refactors no relacionados.
4. **Implementa por cortes verticales:** un comportamiento funcional verificable de backend a pruebas, y frontend mínimo cuando aplique.
5. **Prueba lo cambiado:** unidades, integración, seguridad multiempresa y arquitectura según corresponda.
6. **Documenta solo lo necesario:** actualizar contratos, migraciones, ADR o progreso si el cambio lo requiere.
7. **Entrega resumen reproducible:** cambios, comandos ejecutados, resultados reales, bloqueos, limitaciones y próximo paso.

Si una decisión técnica sigue **PENDIENTE**, pregunta por ella solo si bloquea de verdad el avance; de lo contrario, realiza la mínima implementación reversible, etiquétala como provisional y documenta la hipótesis.

Evita introducir nuevas librerías, servicios externos, patrones o capas sin una necesidad concreta. No cambiar de framework ni convertir el proyecto en microservicios.

## 6. Calidad y pruebas

**Definition of Done por historia:**

- [ ] El caso de uso funciona y cumple los criterios de aceptación.
- [ ] Compila y las pruebas pertinentes pasan, con comandos/resultados reportados.
- [ ] Nuevas reglas de negocio tienen pruebas unitarias relevantes.
- [ ] Acceso multiempresa y permisos tienen pruebas negativas (usuarios y organizaciones ajenos).
- [ ] Cambios de persistencia incluyen migración Flyway versionada, reversible cuando sea viable, y prueba desde BD vacía.
- [ ] Los cambios entre módulos respetan interfaces y verificación de Spring Modulith.
- [ ] Si cambió Angular, se verificaron las rutas y la compilación/pruebas frontend disponibles; autorización sensible comprobada en el backend.
- [ ] Contratos HTTP, errores y validaciones están documentados cuando cambian.
- [ ] No se añadieron secretos ni se amplió el alcance aprobado.

**No afirmes que algo está probado o funcionando si no ejecutaste sus comprobaciones.** Cuando una prueba no pueda ejecutarse, informa el motivo exacto y cómo ejecutarla manualmente.

## 7. Convenciones de implementación

- Código y nombres de clases/paquetes/API en **inglés**; documentación de producto y explicaciones al responsable preferentemente en **español**.
- Usar nombres de dominio claros y DTOs para los límites HTTP y de módulo; no exponer directamente entidades JPA como respuestas públicas.
- Aplicar validación de entrada y respuestas de error consistentes; no devolver trazas internas al cliente.
- Las migraciones se versionan y no se editan retroactivamente si ya fueron aplicadas en entornos compartidos.
- Mantener controlada la complejidad: primero solución directa y segura; abstraer al aparecer un segundo caso real.
- Preferir configuración por variables de entorno para secretos y direcciones; documentar valores de desarrollo **no sensibles**.
- Evitar archivos masivos, funciones con muchas responsabilidades y duplicación entre módulos.

## 8. Contrato de entrega para el agente

Al finalizar cada tarea, responde con este formato breve:

1. **Objetivo / historia:** qué se buscaba completar.
2. **Cambios realizados:** módulos y archivos principales.
3. **Verificación:** comandos y resultado (`PASÓ`, `FALLÓ` o `NO EJECUTADO`), sin inventar pruebas.
4. **Decisiones / advertencias:** supuestos, seguridad y ADR actualizado si corresponde.
5. **Siguiente paso:** una acción concreta del sprint vigente.

Si solo estás diseñando, separa expresamente **propuesta** de **implementación** y no marques historias completadas.

## 9. Ruta recomendada

Seguir el plan de `docs/VERNUDESK_SPRINTS.md`:

- **Sprint 0:** proyecto Spring, modularidad, PostgreSQL, Flyway, tests, documentación de arranque.
- **Sprint 1:** identidad, organizaciones, invitaciones y autorización.
- **Sprint 2:** tickets, comentarios, asignación y adjuntos.
- **Sprint 3:** artículos, PDF, permisos e indexación.
- **Sprint 4:** RAG de agentes/clientes y fuentes.
- **Sprint 5:** entrada de email, notificaciones y dashboard mínimo.
- **Sprint 6:** endurecimiento, pruebas integrales, despliegue y demo.

No adelantar integraciones complejas de sprints futuros sin una dependencia real. Los sprints son un plan adaptable, no autorización para implementar todo de una vez.

## 10. Primera instrucción útil al iniciar el repositorio

> Lee `AGENTS.md`, `CURRENT_SPRINT.md`, `docs/VERNUDESK_CONTEXT.md`, `docs/VERNUDESK_DECISIONES_TECNICAS.md` y `docs/VERNUDESK_SPRINTS.md`. Inspecciona el repositorio y determina el estado real del Sprint 0. Propón el próximo cambio mínimo con los archivos afectados y las pruebas esperadas. No implementes funcionalidades de otros sprints ni asumas decisiones pendientes.
