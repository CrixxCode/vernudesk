# VernuDesk — Cierre del Sprint 0

> **Sprint:** 0 — Fundamentos y arquitectura ejecutable
> **Estado:** COMPLETADO · Entregables reproducidos desde un clon limpio
> **Última actualización del documento:** 2026-12-01
> **Ubicación:** `/docs/SPRINT_0_CIERRE.md`; el sprint operativo se mantiene en `/CURRENT_SPRINT.md`.
> **Fecha de inicio:** 2026-12-01
> **Fecha de cierre:** 2026-12-01
> **Duración orientativa:** 5 días de trabajo efectivo (aprox. 4–6 h/día); no es un compromiso de calendario
> **Objetivo principal:** disponer de un backend Spring Boot que arranque, se conecte a PostgreSQL, ejecute migraciones y valide los límites del monolito modular.
> **Alcance:** exclusivamente Sprint 0. No implementar funcionalidades de negocio de sprints posteriores.
> **Cambio de stack documentado:** Angular + TypeScript es el frontend confirmado (sustituye React). Por petición expresa del responsable se adelantó únicamente el esqueleto Angular; VD-S1-07 continúa pendiente.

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

**Ruta de Docker Compose:** `compose.yaml` en la raíz; PostgreSQL local verificado en `VD-S0-04`.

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
| `VD-S0-01` | P0 | Crear o verificar el repositorio, estructura base y documentos | Completado | Estructura y `git status` revisados el 2026-12-01 |
| `VD-S0-02` | P0 | Generar aplicación Spring Boot con Java 21 y Maven; validar compatibilidad | Completado | Maven, pruebas y arranque con JDK 24 y JDK 21 pasaron; Boot 4.2.0 / Modulith 2.2.0 |
| `VD-S0-03` | P0 | Crear seis paquetes de módulos con APIs mínimas y límites explícitos | Completado | Raíces públicas, paquetes `internal` y dependencias permitidas declarados; Modulith verificó los seis módulos |
| `VD-S0-04` | P0 | Preparar PostgreSQL mediante Docker Compose y configuración local | Completado | PostgreSQL 17.12 saludable; backend local respondió `db: UP` en `/actuator/health` |
| `VD-S0-05` | P0 | Configurar Flyway y crear una migración inicial de prueba | Completado | V1 aplicada automáticamente desde BD vacía; historial `success=true`, salud `db: UP` |
| `VD-S0-06` | P0 | Crear prueba de Spring Modulith y prueba de integración con Testcontainers | Completado | `ApplicationModules.verify()` y PostgreSQL/Testcontainers pasaron con Java 24 y 21 |
| `VD-S0-07` | P1 | Endpoint de salud, instrucciones README y primer ADR | Completado | Prueba HTTP de `/actuator/health` pasó; README y ADR-0002 creados |

### Checklist editable para ejecución

- [x] **VD-S0-01** — Repositorio y estructura inicial.
- [x] **VD-S0-02** — Spring Boot + Java 21 + Maven + versiones compatibles verificadas.
- [x] **VD-S0-03** — Seis módulos vacíos/verificables y contratos de paquete mínimos.
- [x] **VD-S0-04** — PostgreSQL operativo con Docker Compose.
- [x] **VD-S0-05** — Flyway ejecuta la migración inicial desde cero.
- [x] **VD-S0-06** — Verificación modular y Testcontainers pasan.
- [x] **VD-S0-07** — Salud técnica, README y ADR inicial (P1).

**Importante:** mantener sincronizadas la tabla y las casillas. Si una tarea está parcialmente hecha, dejarla sin marcar y anotar el progreso en el registro de sesiones.

**Alcance de VD-S0-03:** en esta fase, la API pública es el paquete raíz de cada módulo; `internal` reserva los detalles privados. No hay métodos de negocio ni implementaciones internas porque aún no existe un caso de uso. Los contratos Java concretos se añadirán cuando aparezca su primer consumidor, sin adelantar sprints posteriores.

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

- [x] Un colaborador puede clonar el repositorio y seguir instrucciones claras para arrancar backend y base de datos.
- [x] La aplicación inicia sin errores con la configuración documentada y no contiene secretos reales versionados.
- [x] PostgreSQL acepta conexiones y Flyway aplica las migraciones desde una base de datos vacía.
- [x] `ApplicationModules.verify()` (o API equivalente para la versión instalada) se ejecuta correctamente.
- [x] Existe una prueba de integración con Testcontainers que se ha ejecutado y ha pasado.
- [x] Ningún módulo importa detalles internos de otro módulo ni existen dependencias circulares.
- [x] Los comandos de verificación y resultados reales están anotados en el registro del sprint.
- [x] Los pendientes de seguridad/configuración se registran; no se simula una seguridad multiempresa aún no implementada.

### Evidencias de verificación

Completar **solo cuando se ejecute**; adaptar los comandos a la estructura efectiva del repositorio:

| Comprobación | Comando o procedimiento real | Resultado | Evidencia / observación |
|---|---|---|---|
| Estado del repositorio | `git status --short --branch` y `rg --files` | PASÓ | Repositorio sin código previo; archivos de marca preexistentes sin seguimiento preservados |
| Compilación y tests | `cd backend && .\mvnw.cmd -q test` | PASÓ | JDK 24 local; 4 pruebas, 0 fallos; incluye PostgreSQL/Testcontainers |
| Compilación y tests con Java 21 | `cd backend && docker run --rm -v "${PWD}:/workspace" -v /var/run/docker.sock:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /workspace maven:3.9.12-eclipse-temurin-21 mvn -q test` | PASÓ | JDK 21.0.10; 4 pruebas, 0 fallos; Docker Desktop con socket y host configurados |
| PostgreSQL local | `docker compose config --quiet`; `docker compose up -d --wait`; `docker compose ps`; `docker compose exec -T database psql -U vernudesk -d vernudesk -tAc 'SELECT current_database(), current_user, version()'` | PASÓ | PostgreSQL 17.12 saludable en `127.0.0.1:5433`; consulta SQL respondió con base y usuario esperados |
| Conexión backend a PostgreSQL | `cd backend && .\mvnw.cmd -q spring-boot:run '-Dspring-boot.run.profiles=local'` con `DB_PASSWORD` del `.env` local; `Invoke-RestMethod http://localhost:8080/actuator/health` | PASÓ | Salud global `UP` y componente `db: UP`; aplicación detenida tras verificar |
| Migraciones Flyway | Previo: `SELECT count(*) FROM information_schema.tables WHERE table_schema='public'` dio `0`; arranque backend `local`; `SELECT installed_rank, version, description, type, script, success FROM flyway_schema_history` | PASÓ | V1 `bootstrap` aplicada automáticamente, tipo SQL, `success=true`; única tabla creada: historial de Flyway |
| Arquitectura modular | `cd backend && .\mvnw.cmd -q test` (`ApplicationModulesTests`) | PASÓ | Seis módulos identificados por nombre; límites y dependencias permitidas válidos tras VD-S0-03 |
| Integración PostgreSQL | `PostgreSqlIntegrationTests` mediante `mvn test` | PASÓ | Contenedor PostgreSQL 17.12 efímero; Flyway aplicó V1 sobre esquema vacío; historial exitoso y única tabla `flyway_schema_history`; contenedor retirado tras la suite |
| Health endpoint | `VernuDeskApplicationTests.healthEndpointIsUp` | PASÓ | Servidor en puerto aleatorio; GET `/actuator/health` respondió 200 y `UP` |
| Angular build | `cd frontend && npm run build` | PASÓ | Angular 22.3.0 / Node 24.20.0 |
| Angular tests | `cd frontend && npm test -- --watch=false` | PASÓ | 2 pruebas, 0 fallos |
| Reproducción desde clon limpio | `git clone --local . <directorio temporal>`; `.env` generado desde `.env.example`; `docker compose up -d --wait`; `cd backend && .\mvnw.cmd -q test`; arranque con perfil `local`; `Invoke-RestMethod http://localhost:18080/actuator/health`; consulta de `flyway_schema_history`; `cd frontend && npm ci --no-audit --no-fund`, `npm run build` y `npm test -- --watch=false` | PASÓ | Commit base `61a8913` y corrección del lockfile `79b5236`; 4 pruebas backend en JDK 24 y JDK 21, V1 `success=true`, salud global y `db: UP`, build Angular y 2 pruebas frontend. El clon no incluyó `.env` ni archivos de marca ajenos. |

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

### Frontend Angular: esqueleto adelantado por petición del responsable

- Registrar `Angular + TypeScript` como stack vigente en todas las referencias del proyecto.
- Se creó una aplicación Angular 22.3.0 única, con Router y pruebas básicas; `VD-S1-07` continúa pendiente de la UI de identidad.
- Node 24.20.0 satisface la matriz oficial de Angular 22; build y tests ejecutados. Véase ADR-0002 y README.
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

**Bloqueos conocidos:** ninguno técnico al cierre. El primer `npm ci` en el clon detectó dependencias opcionales faltantes en `package-lock.json`; se corrigió y la instalación limpia pasó.
**Pendientes de decisión:** autenticación web y proveedores de IA, email o storage; no bloquean el Sprint 0.
**Solicitudes fuera de Sprint 0:** enviarlas a `docs/VERNUDESK_SPRINTS.md` o al backlog correspondiente, sin implementarlas anticipadamente.

| Fecha | Tema | Estado | Responsable / siguiente acción |
|---|---|---|---|
| 2026-11-25 | Verificar existencia y estado del código | Resuelto 2026-12-01 | Se inspeccionó estructura, Git y herramientas |
| 2026-11-25 | Validar versiones Spring compatibles | Resuelto 2026-12-01 | Maven y pruebas con Boot 4.2.0 / Modulith 2.2.0 pasaron en JDK 24 y JDK 21 |
| 2026-11-30 | Adoptar Angular en lugar de React | Esqueleto adelantado por petición expresa | Build y pruebas de Angular 22.3.0 pasaron; UI de VD-S1-07 pendiente |

## 9. Registro de sesiones (actualizar en cada entrega)

| Fecha | Historia(s) | Trabajo realizado | Verificación real | Bloqueos / siguiente paso |
|---|---|---|---|---|
| 2026-11-25 | — | Documento inicial de seguimiento creado; **no se ha escrito ni probado código en este paso** | NO EJECUTADO | Revisar el repositorio; empezar por `VD-S0-01` |
| 2026-11-30 | Documentación / VD-014 | Actualizados documentos para Angular + TypeScript; **sin revisión o modificación del repositorio de aplicación** | NO EJECUTADO (solo documentación) | Inspeccionar repositorio; comenzar por `VD-S0-01`; Angular en `VD-S1-07` |
| 2026-12-01 | VD-S0-01/02/03/06/07 y esqueleto de VD-S1-07 | Generados backend y frontend; seis módulos vacíos; salud HTTP, README y ADR-0002 | Maven: 3 pruebas PASÓ con JDK 24 y 21; Angular build PASÓ y 2 pruebas PASÓ | Siguiente: VD-S0-04, PostgreSQL con Compose; después Flyway/Testcontainers |
| 2026-12-01 | VD-S0-03 | Declaradas API públicas por paquete, áreas `internal` y dependencias permitidas entre los seis módulos; test de nombres y límites reforzado | `cd backend && .\mvnw.cmd -q test`: PASÓ; `docker run ... maven:3.9.12-eclipse-temurin-21 mvn -q test`: PASÓ; 3 pruebas y 0 fallos en ambos | Sin bloqueo; VD-S0-04 sigue como siguiente acción |
| 2026-12-01 | VD-S0-04 | Añadidos Compose con PostgreSQL 17.12, perfil `local`, configuración JDBC y plantilla `.env.example` sin contraseña; README de arranque actualizado | `docker compose config --quiet` y `up -d --wait`: PASÓ; `ps` saludable; `psql SELECT`: PASÓ; backend con perfil `local` y `/actuator/health` con `db: UP`: PASÓ; Maven JDK 24 y 21: 3 pruebas PASÓ en cada entorno; `git diff --check`: PASÓ; `.env` ignorado por Git | Sin bloqueo; siguiente VD-S0-05, Flyway desde BD vacía |
| 2026-12-01 | VD-S0-05 | Integrados starter Flyway y módulo PostgreSQL; V1 técnica sin tablas de negocio; README actualizado | BD antes: 0 tablas; arranque backend local: PASÓ; `flyway_schema_history`: V1 SQL `success=true`; salud global y `db`: `UP`; Maven JDK 24 y 21: 3 pruebas PASÓ en cada entorno; `git diff --check`: PASÓ | Sin bloqueo; siguiente VD-S0-06, integración PostgreSQL/Testcontainers |
| 2026-12-01 | VD-S0-06 | Añadida prueba de integración con PostgreSQL efímero y conexión gestionada por Spring Boot; verificación de Flyway V1 y de tabla de historial; README actualizado | `cd backend && .\mvnw.cmd -q test`: PASÓ, 4 pruebas en JDK 24; `docker run ... maven:3.9.12-eclipse-temurin-21 mvn -q test`: PASÓ, 4 pruebas en JDK 21; `ApplicationModules.verify()` incluido | Sin bloqueo técnico; validar arranque desde checkout limpio para cerrar Sprint 0 |
| 2026-12-01 | Cierre Sprint 0 | Versionada la base técnica; corregido el lockfile Angular tras fallo de `npm ci`; reproducido el README en clon limpio con PostgreSQL aislado | Backend JDK 24: 4/4 PASÓ; JDK 21: `BUILD SUCCESS`, 4/4 PASÓ; Flyway V1 y salud `db: UP`: PASÓ; Angular `npm ci`, build y 2/2 pruebas: PASÓ | Sprint 0 completo; seguir con VD-S1-01 |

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

**Sprint 0 cerrado. Siguiente historia: VD-S1-01.**

Diseñar y migrar el modelo de identidad global, organizaciones, membresías e invitaciones según el plan de Sprint 1. El trabajo operativo se detalla en `CURRENT_SPRINT.md`.

### Instrucción de arranque para el agente

> Lee `AGENTS.md`, `docs/VERNUDESK_CONTEXT.md`, `docs/VERNUDESK_DECISIONES_TECNICAS.md`, `docs/VERNUDESK_SPRINTS.md` y este `CURRENT_SPRINT.md`. Inspecciona el repositorio real. Empieza solo por la siguiente historia pendiente y presenta un plan mínimo, los archivos afectados y las pruebas esperadas. No declares trabajo terminado sin ejecutar la verificación. Al cerrar la sesión, actualiza este archivo con evidencias y bloqueos.

---

**Mantenimiento:** historial preservado al cerrar el Sprint 0; consultar `CURRENT_SPRINT.md` para el Sprint 1.
