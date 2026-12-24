# VernuDesk

VernuDesk es una plataforma SaaS de Helpdesk **multitenant** en desarrollo. Su propósito es que distintas organizaciones gestionen, en una misma plataforma y con sus datos aislados, sus solicitudes de soporte, clientes, agentes, tickets, base de conocimientos y asistentes de IA. Es principalmente un proyecto de aprendizaje y portafolio; el nombre es provisional.

> **Estado actual (2026-12-23):** Sprints 0 a 4 completados (fundamentos; identidad, organizaciones y autorización; tickets; base de conocimientos; asistente RAG con fuentes). El Sprint 5 (correo y métricas básicas) está en curso; seguimiento en [CURRENT_SPRINT.md](CURRENT_SPRINT.md) y cierres en `docs/SPRINT_N_CIERRE.md`. Algunas secciones de este README describen un estado anterior y están pendientes de actualizar.

## Funcionalidades previstas del MVP

Estas funcionalidades están aprobadas, pero **aún no implementadas**:

- Organizaciones aisladas, con identidad global de usuario y membresías por organización (roles Propietario, Administrador, Agente y Cliente) y clientes por invitación.
- Roles y permisos (RBAC) de organización y de plataforma.
- Tickets desde portal web y correo entrante, con estados, prioridades, asignación, comentarios públicos/internos y adjuntos.
- Notificaciones por correo; las respuestas se gestionan en el portal.
- Base de conocimientos con artículos y PDF, con visibilidad interna o compartida con clientes.
- Asistentes de IA con RAG para clientes y agentes, con fuentes citadas y acceso limitado a documentación autorizada.
- Indicadores básicos de tickets y auditoría de acciones relevantes.

El alcance detallado y lo que queda fuera del MVP están en [docs/VERNUDESK_CONTEXT.md](docs/VERNUDESK_CONTEXT.md).

## Stack tecnológico

| Capa | Tecnología | Estado |
|---|---|---|
| Backend | Java 25 LTS, Spring Boot 4.2.0, Spring Modulith 2.2.0, Maven | Implementado (base) |
| Frontend | Angular 22.3.0 + TypeScript | Implementado: login, selección de organización y aceptación de invitación (VD-S1-09); Application Shell con Home, Members e Invitations (VD-S1-10) |
| Base de datos | PostgreSQL 17.12, Flyway; roles separados, esquemas `identity`/`organizations`, RLS y UUID v7; usuarios, organizaciones, membresías e invitaciones | Implementado (esquema y entidades JPA) |
| Pruebas | JUnit, Testcontainers, Spring Modulith Test; Vitest en Angular | Implementado |
| Seguridad | Spring Security: sesión con cookie y CSRF (ADR-0005); RBAC | Autenticación implementada; RBAC pendiente |
| IA | Spring AI con RAG sobre pgvector; Gemini en su nivel gratuito (embeddings y chat, VD-047) | Embeddings implementados (VD-S3-05); RAG pendiente |

## Arquitectura

- **Monolito modular**: una sola aplicación Spring Boot con módulos de dominio cuyos límites verifica Spring Modulith. Módulos aprobados: `identity`, `organizations`, `tickets`, `knowledge`, `assistant`, `communications`, `audit`, `governance` y `storage`. Hoy existen los seis primeros como paquetes vacíos.
- **Multitenancy**: base PostgreSQL compartida con `organization_id`, esquemas por dominio, Row-Level Security y UUID v7. La base (roles, esquemas, contexto de organización por transacción y patrón RLS probado) está implementada desde `VD-S1-01`, y `VD-S1-02` añade usuarios, organizaciones, membresías e invitaciones con RLS ([ADR-0004](docs/adr/0004-modelo-de-identidad-y-organizaciones.md)).
- **Frontend**: una sola aplicación Angular para todos los roles; la autorización siempre se valida en el backend.

Detalle en [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md) y en el diseño de datos [docs/database/](docs/database/README.md).

## Estructura del repositorio

```text
vernudesk/
├── backend/          # Spring Boot (Maven Wrapper incluido)
├── frontend/         # Aplicación Angular
├── docs/             # Contexto, decisiones, sprints, ADR, diseño de datos, arranque local y marca
├── .github/          # Reservado; todavía sin CI configurado
├── docker/           # Roles de PostgreSQL (initdb) y datos de demostración solo locales (dev-seed)
├── compose.yaml      # PostgreSQL local
├── .env.example      # Plantilla de variables locales (sin contraseña)
├── AGENTS.md         # Instrucciones para agentes de IA
└── CURRENT_SPRINT.md # Sprint activo
```

## Requisitos previos

- JDK 25 (el proyecto compila para Java 25; por ejemplo, Eclipse Temurin 25 con `winget install EclipseAdoptium.Temurin.25.JDK`) y el Maven Wrapper incluido en `backend/`. Si tienes varios JDK, comprueba con `java -version` o `JAVA_HOME` que se usa el 25.
- Node.js compatible con Angular 22 (`^22.22.3`, `^24.15.0` o `>=26.0.0`) y npm.
- Docker Engine con Docker Compose (PostgreSQL local y Testcontainers).

## Instalación y ejecución

La guía paso a paso para Windows está en [docs/ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md). Resumen:

### PostgreSQL local

Desde la raíz, crear un archivo local de variables y escribir contraseñas propias, distintas y sin comillas, en `DB_ADMIN_PASSWORD`, `DB_OWNER_PASSWORD` y `DB_APP_PASSWORD`:

```powershell
Copy-Item .env.example .env
# Editar .env y completar las tres contraseñas
docker compose up -d --wait
```

Compose usa PostgreSQL 17 con pgvector 0.8.7 (imagen fija `pgvector/pgvector:0.8.7-pg17-bookworm`, ADR-0011) y publica el puerto `5433` solo en `127.0.0.1` (cambiable con `DB_PORT`). Los datos persisten en un volumen Docker; `.env` está excluido de Git. Al inicializar el volumen, [`docker/postgres/initdb/10-create-roles.sh`](docker/postgres/initdb/10-create-roles.sh) crea dos roles: `vernudesk_owner`, dueño de los objetos, con el que Flyway migra; y `vernudesk_app`, sin `SUPERUSER` ni `BYPASSRLS`, con el que se conecta el backend para que se aplique Row-Level Security. El superusuario `DB_ADMIN_USER` solo inicializa el volumen: además crea la extensión `vector` ([`20-create-extensions.sh`](docker/postgres/initdb/20-create-extensions.sh)), que no es de confianza y ningún otro rol puede crear. Detalles en [ADR-0003](docs/adr/0003-roles-de-base-de-datos-y-rls.md).

> **Volúmenes creados antes de VD-S1-01:** el script de roles solo se ejecuta sobre un volumen vacío y las variables `DB_USER`/`DB_PASSWORD` ya no se usan. Actualiza `.env` según `.env.example` y recrea la base con `docker compose down -v` seguido de `docker compose up -d --wait`. **`down -v` borra los datos locales**; antes de VD-S1-01 solo contenían el historial de la migración V1.

> **Volúmenes creados antes de VD-S3-05** (imagen `postgres:17.12-alpine3.23`): la migración `V10` necesita la extensión `vector`, que solo se crea al inicializar un volumen vacío, y el cambio de Alpine a Debian cambia la biblioteca de ordenación del texto. Recrea la base con `docker compose down -v` y `docker compose up -d --wait`, borra `backend/data/storage` y vuelve a cargar los datos de demostración. **`down -v` borra los datos locales.**

Para detener la base sin borrar datos: `docker compose stop`. No usar `down -v` si se quieren conservar los datos.

### Backend

En PowerShell, desde la raíz, importar las variables de `.env` al proceso y arrancar con el perfil `local`:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^(DB_[A-Z_]+|GEMINI_API_KEY)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
Set-Location backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

En macOS o Linux, después de crear `.env` y ejecutar `docker compose up -d --wait` desde la raíz:

```sh
while IFS='=' read -r key value; do
    case "$key" in DB_NAME|DB_PORT|DB_OWNER_USER|DB_OWNER_PASSWORD|DB_APP_USER|DB_APP_PASSWORD|GEMINI_API_KEY) export "$key=$value";; esac
done < .env
cd backend
./mvnw test
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

La salud técnica se consulta en `http://localhost:8080/actuator/health`: el componente `db` debe estar `UP`. Al arrancar, Flyway aplica las migraciones pendientes con el rol dueño: `V1__bootstrap.sql` (comprobación del mecanismo), `V2__database_foundation.sql` (esquemas `identity` y `organizations`, permisos del rol de aplicación, `uuid_generate_v7()` y `current_organization_id()`) `V3__identity_and_organizations.sql` (usuarios, organizaciones, membresías, invitaciones y sus políticas RLS) `V4__password_credentials.sql` (contraseñas, solo como hash) y `V5__rbac_catalog.sql` (catálogo de roles y permisos y matriz v1, [ADR-0006](docs/adr/0006-catalogo-rbac-y-matriz-de-permisos.md)). Para ver el historial:

```powershell
docker compose exec -T database sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT version, description, installed_by, success FROM flyway_schema_history"'
```

`mvnw test` solo necesita Docker en marcha: Testcontainers inicia un PostgreSQL efímero con el mismo script de roles, sin Compose ni `.env`. Se ejecuta desde `backend/`, porque las pruebas leen el script en `../docker/postgres/initdb/`. El backend expone la salud técnica y la autenticación ([ADR-0005](docs/adr/0005-autenticacion-web-con-sesion-y-csrf.md)): `GET /api/auth/csrf`, `POST /api/auth/login`, `GET /api/auth/me` y `POST /api/auth/logout`; además, `GET /api/organizations` devuelve las organizaciones activas de la cuenta con su rol en cada una (VD-S1-06). Todo lo demás exige sesión o se rechaza. Todavía no hay forma de crear cuentas con contraseña desde la aplicación (llegará con las invitaciones, VD-S1-08).

Con el perfil `local`, la documentación de la API está en `http://localhost:8080/swagger-ui.html` (documento OpenAPI en `/v3/api-docs`, VD-035). Para probar endpoints con sesión, ejecuta primero `GET /api/auth/csrf` y después `POST /api/auth/login`: Swagger UI envía el token CSRF por ti. Fuera del perfil `local` la documentación está desactivada y sus rutas se rechazan.

Para tener una cuenta con la que iniciar sesión en local, carga los datos de demostración (`docker/postgres/dev-seed/demo-data.sql`: una cuenta por rol, `owner@`, `admin@`, `agent@` y `customer@demo.vernudesk.test` en la organización `demo`, y `operator@demo.vernudesk.test` como operador de plataforma; una segunda organización, `harbor`, y una biblioteca de artículos de demostración en cada una para probar el asistente). El comando y las credenciales están en [docs/ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md#datos-de-demostración-opcional-solo-local). Solo para desarrollo local.

La cookie de sesión es `Secure` por defecto; el perfil `local` la desactiva porque usa HTTP. Fuera de local, sirve el backend detrás de HTTPS y no definas `SESSION_COOKIE_SECURE=false`.

Invitaciones (VD-S1-08, VD-037): mientras no haya correo saliente, `POST /api/organizations/{id}/invitations` devuelve una sola vez el token y el enlace de aceptación, que quien invita comparte a mano. Dos variables opcionales, sin secretos: `INVITATIONS_ACCEPT_URL` (página de aceptación del frontend; por defecto `http://localhost:4200/invitations/accept`, a la que se añade `#organization=…&token=…`) e `INVITATIONS_TIME_TO_LIVE` (caducidad en formato ISO-8601; por defecto `P7D`).

Adjuntos de tickets (VD-S2-05, ADR-0009): los archivos se guardan en disco, fuera de PostgreSQL, bajo `VERNUDESK_STORAGE_ROOT` (opcional; por defecto `./data/storage`, relativo al directorio desde el que arranca el backend, normalmente `backend/data/storage`, excluido de Git). Hasta 5 archivos de 10 MB por petición; tipos PDF, PNG, JPEG, WebP y texto UTF-8. Los PDF de la base de conocimientos (VD-S3-02, VD-045) van al mismo directorio, uno por petición y hasta 20 MB. En un despliegue, ese directorio necesita disco persistente con copia de seguridad (P-9).

Indexación de la base de conocimientos (VD-S3-04, ADR-0010): el backend procesa en segundo plano los documentos pendientes cada 5 segundos (extrae el texto de los PDF con Apache PDFBox y los divide en fragmentos). La variable opcional `KNOWLEDGE_INDEXING_ENABLED=false` lo desactiva; los documentos quedan en «pendiente» hasta que se vuelva a activar.

Embeddings (VD-S3-05, ADR-0011, VD-047): cada fragmento recibe un vector de 768 dimensiones de Google Gemini (`gemini-embedding-001`) en su **nivel gratuito**. Hace falta la variable opcional `GEMINI_API_KEY`, una clave de Google AI Studio creada en un proyecto **sin facturación**, que así no puede generar cargos. Sin clave, el backend arranca igual y los documentos esperan en «pendiente» sin gastar intentos. Si se agota la cuota gratuita, el documento se reintenta a los 1, 5 y 30 minutos y, si sigue sin cuota, queda «fallido» y se puede reindexar más tarde. La misma clave habilita el chat del asistente (`gemini-3.5-flash-lite`, ADR-0013, VD-050); sin ella, el asistente no está disponible. **Solo datos de demostración:** Google puede usar lo que recibe su nivel gratuito. La clave va en `.env`, nunca en Git.

### Frontend

Desde `frontend/`:

```powershell
npm ci
npm start
```

Abrir `http://localhost:4200/`. Para comprobar la aplicación:

```powershell
npm run build
npm test -- --watch=false
npm run i18n:check
```

La interfaz está en inglés y español (VD-049, ADR-0012). Tras marcar textos nuevos con `i18n` o `$localize`, `npm run i18n:extract` regenera `src/locale/messages.json`; la traducción se escribe a mano en `src/locale/messages.es.json`, con el mismo identificador. `npm run i18n:check` falla si falta alguna.

`npm start` sirve la aplicación con un proxy de desarrollo (`frontend/proxy.conf.json`) que envía `/api` a `http://localhost:8080`, así que el backend debe estar en marcha en ese puerto. Las llamadas son del mismo origen y `HttpClient` copia la cookie `XSRF-TOKEN` en la cabecera `X-XSRF-TOKEN` (ADR-0005); la sesión no se guarda en el navegador. Pantallas disponibles (VD-S1-09): `/login`, `/organizations`, `/o/{organizationId}` (provisional hasta el shell) e `/invitations/accept`, que abre el enlace de una invitación. Para entrar, usa las cuentas de demostración del arranque local.

## Documentación

| Documento | Contenido |
|---|---|
| [docs/VERNUDESK_CONTEXT.md](docs/VERNUDESK_CONTEXT.md) | Contexto del producto, alcance, arquitectura y estado |
| [docs/VERNUDESK_DECISIONES_TECNICAS.md](docs/VERNUDESK_DECISIONES_TECNICAS.md) | Registro oficial de decisiones y pendientes |
| [docs/VERNUDESK_SPRINTS.md](docs/VERNUDESK_SPRINTS.md) | Plan de sprints |
| [CURRENT_SPRINT.md](CURRENT_SPRINT.md) | Sprint activo |
| [docs/database/](docs/database/README.md) | Diseño de base de datos v1.0 (referencia) |
| [docs/adr/](docs/adr/) | Decisiones arquitectónicas registradas |
| [docs/ARRANQUE_LOCAL.md](docs/ARRANQUE_LOCAL.md) | Arranque local paso a paso |
| [docs/BRAND_GUIDELINES.md](docs/BRAND_GUIDELINES.md) | Identidad visual (propuesta) |
| [AGENTS.md](AGENTS.md) | Instrucciones para agentes de IA |

## Pendiente

Autenticación web, proveedores de IA, correo y almacenamiento, despliegue de la demo y CI siguen sin decidir o sin configurar. La lista completa está en el [registro de decisiones](docs/VERNUDESK_DECISIONES_TECNICAS.md#9-decisiones-abiertas-no-inventar-respuestas).
