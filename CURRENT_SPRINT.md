# VernuDesk — Sprint actual

> **Sprint:** 0 — Fundamentos y arquitectura ejecutable  
> **Estado:** PLANIFICADO · Sin ejecución verificada  
> **Última actualización del documento:** 2026-11-30  
> **Ubicación:** `/CURRENT_SPRINT.md` (raíz); contexto y planificación bajo `/docs/`.  
> **Fecha de inicio:** Por definir  
> **Fecha de cierre:** Por definir  
> **Duración orientativa:** 5 días de trabajo efectivo (aprox. 4–6 h/día); no es un compromiso de calendario  
> **Objetivo principal:** disponer de un backend Spring Boot que arranque, se conecte a PostgreSQL, ejecute migraciones y valide los límites del monolito modular.  
> **Alcance:** exclusivamente Sprint 0. No implementar funcionalidades de negocio de sprints posteriores.
> **Cambio de stack documentado:** Angular + TypeScript es el frontend confirmado (sustituye React). No implica iniciar la aplicación Angular en Sprint 0 ni declarar código frontend implementado.

## 1. Antes de actuar: instrucciones para el agente

1. Leer [`AGENTS.md`](./AGENTS.md), [`docs/VERNUDESK_CONTEXT.md`](./docs/VERNUDESK_CONTEXT.md), [`docs/VERNUDESK_DECISIONES_TECNICAS.md`](./docs/VERNUDESK_DECISIONES_TECNICAS.md) y [`docs/VERNUDESK_SPRINTS.md`](./docs/VERNUDESK_SPRINTS.md).
2. Inspeccionar **el estado real del repositorio** (`git status`, estructura de carpetas, archivos, configuración y pruebas) antes de escribir código. **No asumir que el proyecto ya fue creado**.
3. Trabajar solo en la **próxima tarea pendiente** que esté desbloqueada; proponer un cambio pequeño y comprobable antes de implementarlo.
4. Respetar el monolito modular y las decisiones **confirmadas**. Las versiones y herramientas **recomendadas** deben validarse antes de fijarlas; no convertir decisiones pendientes en decisiones definitivas sin documentarlo.
5. Ejecutar las verificaciones pertinentes; registrar en este archivo los comandos y su resultado real. Si no se ejecutaron, anotar `NO EJECUTADO` y el motivo.
6. No marcar casillas como terminadas por haber generado archivos: exigir evidencia funcional, prueba o revisión verificable.
7. Antes de terminar cada sesión, actualizar **Estado**, **Registro de sesiones**, **Bloqueos**, **Siguiente acción** y las tareas realmente completadas.

**Regla de seguimiento:** `PLANIFICADO` → `EN CURSO` → `EN VALIDACIÓN` → `COMPLETADO`. El estado solo se cambia con evidencia. No marcar `COMPLETADO` si faltan criterios P0.

## 2. Resultado esperado del sprint

**Ruta prevista para Docker Compose:** `compose.yaml` en la raíz cuando se implemente `VD-S0-04`; el archivo aún no está confirmado en el repositorio.

Al finalizar el Sprint 0 debe existir:

- Un repositorio organizado con `backend/`, `frontend/`, `docs/`, `docs/adr/`, `.github/` y los archivos de control en la raíz.
- Una aplicación Java/Spring Boot gestionada con Maven, con **seis módulos de negocio identificables**: `identity`, `organizations`, `tickets`, `knowledge`, `assistant` y `communications`; sin lógica de negocio adelantada.
- PostgreSQL levantado con Docker Compose y configuración segura para desarrollo local.
- Flyway aplicando una migración inicial de prueba desde una base vacía.
- Una prueba de arquitectura de Spring Modulith y una prueba de integración con PostgreSQL/Testcontainers que **hayan pasado**.
- Un endpoint técnico de salud y un README reproducible de arranque.
- Un primer ADR que registre las decisiones efectivamente adoptadas durante el arranque.

**Demostración final:** levantar PostgreSQL, arrancar la aplicación, consultar el estado de salud y ejecutar la batería de pruebas relevante sin pasos ocultos.

## 3. Backlog comprometido del Sprint 0

> Identificadores alineados con el plan maestro. P0 = indispensable para terminar el sprint; P1 = deseable, puede diferirse si la capacidad no alcanza.

| ID | Prioridad | Tarea | Estado | Evidencia requerida |
|---|---|---|---|---|
| `VD-S0-01` | P0 | Crear o verificar el repositorio, estructura base y documentos | Pendiente | Árbol de carpetas y `git status` revisados |
| `VD-S0-02` | P0 | Generar aplicación Spring Boot con Java 21 y Maven; validar compatibilidad | Pendiente | `mvn test`/wrapper y arranque funcionando; dependencias justificadas |
| `VD-S0-03` | P0 | Crear seis paquetes de módulos con APIs mínimas y límites explícitos | Pendiente | Paquetes identificados sin imports cruzados a `internal` |
| `VD-S0-04` | P0 | Preparar PostgreSQL mediante Docker Compose y configuración local | Pendiente | Contenedor saludable y conexión desde backend |
| `VD-S0-05` | P0 | Configurar Flyway y crear una migración inicial de prueba | Pendiente | Migración aplicada automáticamente sobre BD vacía |
| `VD-S0-06` | P0 | Crear prueba de Spring Modulith y prueba de integración con Testcontainers | Pendiente | Tests ejecutados con resultado `PASÓ` |
| `VD-S0-07` | P1 | Endpoint de salud, instrucciones README y primer ADR | Pendiente | Endpoint comprobado; pasos y ADR revisados |

### Checklist editable para ejecución

- [ ] **VD-S0-01** — Repositorio y estructura inicial.
- [ ] **VD-S0-02** — Spring Boot + Java 21 + Maven + versiones compatibles verificadas.
- [ ] **VD-S0-03** — Seis módulos vacíos/verificables y contratos mínimos.
- [ ] **VD-S0-04** — PostgreSQL operativo con Docker Compose.
- [ ] **VD-S0-05** — Flyway ejecuta la migración inicial desde cero.
- [ ] **VD-S0-06** — Verificación modular y Testcontainers pasan.
- [ ] **VD-S0-07** — Salud técnica, README y ADR inicial (P1).

**Importante:** mantener sincronizadas la tabla y las casillas. Si una tarea está parcialmente hecha, dejarla sin marcar y anotar el progreso en el registro de sesiones.

## 4. Orden de implementación y dependencias

| Secuencia sugerida | Trabajo | Depende de |
|---|---|---|
| 1 | `VD-S0-01` — Revisar/crear estructura | Ninguna |
| 2 | `VD-S0-02` — Inicializar Spring Boot y comprobar versiones | 01 |
| 3 | `VD-S0-03` — Declarar los seis módulos | 02 |
| 4 | `VD-S0-04` — Docker Compose y PostgreSQL | 02 |
| 5 | `VD-S0-05` — Flyway y migración de prueba | 04 |
| 6 | `VD-S0-06` — Pruebas de modularidad e integración | 03, 04, 05 |
| 7 | `VD-S0-07` — Salud, README, ADR y demo | 02–06 |

Se permite reorganizar pasos si favorece una entrega pequeña, siempre que se documenten las dependencias y no se amplíe el alcance.

## 5. Criterios de aceptación (Definition of Done del sprint)

- [ ] Un colaborador puede clonar el repositorio y seguir instrucciones claras para arrancar backend y base de datos.
- [ ] La aplicación inicia sin errores con la configuración documentada y no contiene secretos reales versionados.
- [ ] PostgreSQL acepta conexiones y Flyway aplica las migraciones desde una base de datos vacía.
- [ ] `ApplicationModules.verify()` (o API equivalente para la versión instalada) se ejecuta correctamente.
- [ ] Existe una prueba de integración con Testcontainers que se ha ejecutado y ha pasado.
- [ ] Ningún módulo importa detalles internos de otro módulo ni existen dependencias circulares.
- [ ] Los comandos de verificación y resultados reales están anotados en el registro del sprint.
- [ ] Los pendientes de seguridad/configuración se registran; no se simula una seguridad multiempresa aún no implementada.

### Evidencias de verificación

Completar **solo cuando se ejecute**; adaptar los comandos a la estructura efectiva del repositorio:

| Comprobación | Comando o procedimiento real | Resultado | Evidencia / observación |
|---|---|---|---|
| Estado del repositorio | `git status` | NO EJECUTADO | Repositorio no inspeccionado en esta planificación |
| Compilación y tests | `cd backend && ./mvnw test` (si existe wrapper) | NO EJECUTADO | Pendiente de crear/verificar backend |
| PostgreSQL local | `docker compose -f compose.yaml up -d` (cuando exista el archivo raíz) | NO EJECUTADO | Pendiente de crear/verificar Compose |
| Migraciones Flyway | Arranque con BD limpia / inspección de historial | NO EJECUTADO | Pendiente |
| Arquitectura modular | Test `ApplicationModules.verify()` | NO EJECUTADO | Pendiente |
| Integración PostgreSQL | Testcontainers | NO EJECUTADO | Pendiente |
| Health endpoint | Ruta configurada, posiblemente `/actuator/health` | NO EJECUTADO | Pendiente de configurar/verificar |

> No marcar ninguna verificación como `PASÓ` sin haberla ejecutado. No asumir que los comandos de ejemplo o las rutas existen.

## 6. Decisiones vigentes y asuntos por resolver

### Confirmado

- Backend: **Java + Spring Boot**.
- Frontend: **Angular + TypeScript** (decisión confirmada el 30-11-2026; reemplaza React).
- Arquitectura: **monolito modular**, una sola aplicación backend desplegable.
- Producto: SaaS multiempresa con identidad global y membresías por organización.
- Alcance del MVP: definido en los documentos generales; **no se implementa aquí**.
- Nombre `VernuDesk`: **provisional** para desarrollo interno.

### Base de diseño / recomendaciones a validar durante este sprint

- Spring Modulith, seis módulos y estructura `package-by-feature`.
- Java 21 LTS, Maven, PostgreSQL, Flyway, Docker Compose, JUnit y Testcontainers.
- Versiones objetivo discutidas: Spring Boot `4.2.0`, Spring Modulith `2.2.x` y Spring AI `2.1.0`. **Comprobar compatibilidad real, disponibilidad de artefactos y compilación** antes de fijar versiones; Spring AI **no se integra en Sprint 0**.
- PostgreSQL + pgvector para el futuro RAG; no montar infraestructura vectorial adicional durante Sprint 0 salvo una necesidad técnica demostrable.

### Frontend Angular: planificación sin ejecución

- Registrar `Angular + TypeScript` como stack vigente en todas las referencias del proyecto.
- No crear ni migrar código Angular durante Sprint 0 por defecto; `VD-S1-07` contempla el esqueleto Angular y la UI inicial de identidad.
- Antes de crear la aplicación, seleccionar versiones de Angular y Node compatibles, y dejar documentadas las instrucciones de build/test efectivas.
- La autorización multiempresa permanece exclusivamente en el backend; *guards* del frontend solo mejoran la navegación.

### Pendiente y NO bloqueante del Sprint 0

- Estrategia final de autenticación web: sesiones/cookies con CSRF es recomendación, no acuerdo cerrado.
- Proveedor de chat y embeddings de IA.
- Proveedor de correo entrante/saliente.
- Servicio de almacenamiento de PDFs y adjuntos.
- Hosting/despliegue final.

**Acción si aparece una incompatibilidad técnica:** documentar versiones probadas y proponer el ajuste mínimo; no modificar silenciosamente las decisiones registradas.

## 7. Riesgos concretos

| Riesgo | Impacto | Prevención |
|---|---|---|
| Combinación de versiones Spring incompatible | Bloquea arranque | Validar BOM, coordenadas Maven y prueba mínima al principio |
| Diseñar todos los módulos como si ya existieran sus funcionalidades | Aumenta complejidad | Solo paquetes, contratos mínimos y prueba de arquitectura |
| Entorno local no reproducible | Dificulta pruebas/portafolio | Docker Compose, variables documentadas y arranque desde cero |
| Documentar código no existente como completado | Desinforma al agente siguiente | Revisión de archivos, comandos reales y checklist actualizado |
| Exponer contraseñas o tokens en el repositorio | Incidente de seguridad | `.gitignore`, variables de entorno y datos de ejemplo no sensibles |

## 8. Bloqueos, pendientes y cambios de alcance

**Bloqueos conocidos:** ninguno confirmado; el repositorio de código aún no se ha inspeccionado.  
**Pendientes de decisión:** versiones finalmente compatibles y pequeños detalles de arranque; no bloquear el sprint por proveedores de IA, email o storage.  
**Solicitudes fuera de Sprint 0:** enviarlas a `docs/VERNUDESK_SPRINTS.md` o al backlog correspondiente, sin implementarlas anticipadamente.

| Fecha | Tema | Estado | Responsable / siguiente acción |
|---|---|---|---|
| 2026-11-25 | Verificar existencia y estado del código | Pendiente | Agente: inspeccionar repositorio antes del primer cambio |
| 2026-11-25 | Validar versiones Spring compatibles | Pendiente | Agente: comprobar artefactos oficiales y compilación mínima |
| 2026-11-30 | Adoptar Angular en lugar de React | Decisión documentada; sin ejecución de código | Agente: respetar VD-014 y ADR-0001; crear frontend al llegar a VD-S1-07 |

## 9. Registro de sesiones (actualizar en cada entrega)

| Fecha | Historia(s) | Trabajo realizado | Verificación real | Bloqueos / siguiente paso |
|---|---|---|---|---|
| 2026-11-25 | — | Documento inicial de seguimiento creado; **no se ha escrito ni probado código en este paso** | NO EJECUTADO | Revisar el repositorio; empezar por `VD-S0-01` |
| 2026-11-30 | Documentación / VD-014 | Actualizados documentos para Angular + TypeScript; **sin revisión o modificación del repositorio de aplicación** | NO EJECUTADO (solo documentación) | Inspeccionar repositorio; comenzar por `VD-S0-01`; Angular en `VD-S1-07` |

### Formato de cierre de cada sesión

```text
Fecha:
Historia / ID:
Archivos creados o modificados:
Resultado funcional:
Comandos ejecutados:
Pruebas: PASÓ / FALLÓ / NO EJECUTADO (indicar motivo)
Decisiones / ADR:
Bloqueos:
Próxima acción concreta:
```

## 10. Siguiente acción única

**`VD-S0-01` — Inspeccionar el repositorio de VernuDesk y establecer su estado real.**

Si no existe aún, preparar la estructura mínima del repositorio sin crear implementaciones de tickets, identidad, RAG ni correo. A continuación abordar `VD-S0-02` y verificar el arranque de Spring Boot antes de añadir más infraestructura.

### Instrucción de arranque para el agente

> Lee `AGENTS.md`, `docs/VERNUDESK_CONTEXT.md`, `docs/VERNUDESK_DECISIONES_TECNICAS.md`, `docs/VERNUDESK_SPRINTS.md` y este `CURRENT_SPRINT.md`. Inspecciona el repositorio real. Empieza solo por la siguiente historia pendiente y presenta un plan mínimo, los archivos afectados y las pruebas esperadas. No declares trabajo terminado sin ejecutar la verificación. Al cerrar la sesión, actualiza este archivo con evidencias y bloqueos.

---

**Mantenimiento:** cuando el Sprint 0 cumpla sus criterios de aceptación, actualizar el estado a `COMPLETADO`, registrar su demo y sustituir aquí el contenido operativo por el Sprint 1, conservando el historial en el plan de sprints o en un archivo de cierre dedicado.
