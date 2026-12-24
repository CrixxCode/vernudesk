# Arranque local de VernuDesk

Estas instrucciones usan PowerShell en Windows. Ejecuta cada bloque desde la raíz del repositorio (`vernudesk/`), salvo cuando se indique otra carpeta. Necesitas Docker Desktop en marcha, JDK 25 (`java -version` debe mostrar 25; si no, ajusta `JAVA_HOME`) y una versión de Node.js compatible con Angular 22 (`^22.22.3`, `^24.15.0` o `>=26.0.0`). El proyecto incluye Maven Wrapper; no necesitas instalar Maven por separado.

## 1. Preparar y arrancar PostgreSQL

La primera vez, crea `.env` a partir de la plantilla y escribe tres contraseñas locales distintas, sin comillas: `DB_ADMIN_PASSWORD` (superusuario que solo inicializa el volumen), `DB_OWNER_PASSWORD` (rol dueño, usado por Flyway) y `DB_APP_PASSWORD` (rol sin privilegios del backend). `.env` está excluido de Git.

**Si tu volumen se creó antes de VD-S1-01** (tu `.env` tiene `DB_USER`/`DB_PASSWORD`): añade a `.env` las variables nuevas de `.env.example` y recrea la base con `docker compose down -v`. Ese comando **borra los datos locales**; hasta VD-S1-01 solo contenían el historial de la migración V1. El script que crea los roles solo se ejecuta sobre un volumen vacío.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
docker compose up -d --wait
docker compose ps
```

**Si tu volumen se creó antes de VD-S3-05** (imagen `postgres:17.12-alpine3.23`): la migración `V10` necesita la extensión `vector`, que el superusuario solo crea al inicializar un volumen vacío (`docker/postgres/initdb/20-create-extensions.sh`), y la imagen nueva usa Debian en lugar de Alpine. Recrea la base con `docker compose down -v` (**borra los datos locales**), borra `backend/data/storage` y vuelve a cargar los datos de demostración.

La base de datos (PostgreSQL 17 con pgvector 0.8.7, ADR-0011) se ejecuta en segundo plano y escucha en `127.0.0.1:5433` por defecto. `docker compose ps` debe mostrar el servicio `database` como `healthy`. En el primer arranque, `docker/postgres/initdb/10-create-roles.sh` crea los roles `vernudesk_owner` y `vernudesk_app` ([ADR-0003](adr/0003-roles-de-base-de-datos-y-rls.md)). No cambies las contraseñas de `.env` después de crear el volumen sin actualizar también las almacenadas en PostgreSQL.

## 2. Arrancar el backend

Abre **otra terminal PowerShell** en la raíz del repositorio. Importa las variables de `.env` a esa terminal y arranca Spring Boot con el perfil `local`:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^(DB_[A-Z_]+|GEMINI_API_KEY)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
Set-Location backend
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

Así también se importa `GEMINI_API_KEY`, la clave opcional de los embeddings y del chat del asistente (más abajo).

Deja esta terminal abierta. Comprueba `http://localhost:8080/actuator/health` en el navegador: el estado general y el componente `db` deben ser `UP`. Flyway aplica automáticamente las migraciones pendientes al iniciar, con el rol dueño; el backend se conecta con el rol de aplicación.

Para explorar y probar la API, abre `http://localhost:8080/swagger-ui.html` (solo con el perfil `local`, VD-035). Ejecuta primero `GET /api/auth/csrf` y luego `POST /api/auth/login`; Swagger UI copia la cookie `XSRF-TOKEN` en la cabecera `X-XSRF-TOKEN`, y el navegador conserva la cookie de sesión para las llamadas siguientes.

### Datos de demostración (opcional, solo local)

Las cuentas nuevas solo se crean aceptando una invitación (VD-S1-08), y para invitar hace falta una cuenta con permiso en una organización. Para empezar, carga los datos de demostración en el PostgreSQL de Compose **después** de que el backend haya arrancado una vez (necesita las migraciones aplicadas). Desde la raíz del repositorio:

```powershell
docker compose cp docker/postgres/dev-seed/demo-data.sql database:/tmp/demo-data.sql
docker compose exec -T database sh -c 'psql -v ON_ERROR_STOP=1 -U "$DB_OWNER_USER" -d "$POSTGRES_DB" -f /tmp/demo-data.sql'
```

El archivo se copia al contenedor en lugar de pasarlo por una tubería porque Windows PowerShell 5.1 convertiría las tildes de los artículos en `?`. Las mismas dos órdenes funcionan en Git Bash.

Todas las cuentas usan la contraseña `VernuDesk-Demo-2026`. Hay dos organizaciones activas: `demo` («Demo Organization») y `harbor` («Harbor Demo»). La segunda sirve para comprobar que nada cruza entre organizaciones, tampoco en el asistente.

| Cuenta | Rol |
|---|---|
| `owner@demo.vernudesk.test` («Demo Owner») | `OWNER` de `demo` |
| `admin@demo.vernudesk.test` («Demo Admin») | `ADMIN` de `demo` |
| `agent@demo.vernudesk.test` («Demo Agent») | `AGENT` de `demo` y `CUSTOMER` de `harbor` (la misma cuenta con un rol distinto en cada organización) |
| `customer@demo.vernudesk.test` («Demo Customer») | `CUSTOMER` de `demo` |
| `operator@demo.vernudesk.test` («Demo Operator») | `PLATFORM_OPERATOR`, sin membresía (no ve ninguna organización) |
| `owner@harbor.vernudesk.test` («Harbor Owner») | `OWNER` de `harbor` |
| `customer@harbor.vernudesk.test` («Harbor Customer») | `CUSTOMER` de `harbor` |

Cada organización tiene una biblioteca publicada de artículos de demostración, inventados y en español, con uno en inglés. Algunos son internos y otros están compartidos con los clientes, y son la base de las respuestas del asistente.
- **En `demo`:** contraseña, facturación, reembolsos (política compartida y excepciones internas), credenciales filtradas, incidencias críticas, horario de soporte y exportación de datos.
- **En `harbor`:** una política de reembolsos distinta (saldo a favor en 30 días), seguimiento de envíos y un procedimiento interno.

El script los deja en la cola de indexación. Con `GEMINI_API_KEY`, el backend los indexa en unos segundos; sin ella, quedan «pendientes».

Preguntas para probar el asistente:
- «Me cobraron hace 20 días, ¿me pueden reembolsar?»: el personal de `demo` recibe también la excepción interna y el cliente solo la política compartida.
- «¿Puedo pedir que me devuelvan el dinero?» con `agent@demo.vernudesk.test` en `harbor`: responde con la política de Harbor, nunca con la de `demo`.

El script se ejecuta como rol dueño en una sola transacción y fija el contexto de cada organización para respetar RLS. Necesita las migraciones hasta `V10`. Se puede repetir: conserva las mismas filas y restablece contraseñas, roles y estados. Los artículos que se cambiaron desde la biblioteca, en el título, el texto, la visibilidad o la publicación, vuelven a su versión y se indexan de nuevo, igual que los que fallaron; los demás no se tocan. Si otra fila ya usa uno de esos correos o el *slug*, o la organización ya tiene otro `OWNER` activo, falla y no cambia nada. **No lo ejecutes fuera de tu entorno local:** la contraseña está publicada en el repositorio. No es una migración de Flyway ni está en `initdb/`, así que nunca se ejecuta solo. Tampoco es el mecanismo de alta de organizaciones, que es la API del operador descrita abajo (VD-038). `DemoSeedIntegrationTests` lo ejecuta contra las migraciones en cada `mvnw test`.

Con esos datos, en Swagger UI: `GET /api/auth/csrf`, después `POST /api/auth/login` con la cuenta de demostración y, por último, `GET /api/auth/me` o `GET /api/organizations` (devuelve `demo` con el rol de la cuenta; vacío para el operador). Con el `id` de `demo`, `GET /api/organizations/{organizationId}` y `GET /api/organizations/{organizationId}/members` muestran la autorización por permiso: el cliente lee la organización pero recibe `403` en los miembros, y el operador recibe `404` en ambas.

Para probar una invitación (VD-S1-08) con `admin@demo.vernudesk.test`: `POST /api/organizations/{organizationId}/invitations` con `{"email":"…","role":"CUSTOMER"}` devuelve una sola vez `token` y `acceptUrl`. Después, sin sesión (o desde una ventana privada), `GET /api/auth/csrf`, `POST /api/invitations/preview` con `{"organizationId":"…","token":"…"}` y `POST /api/invitations/accept` con los mismos campos más `displayName` y `password` (12 caracteres como mínimo) para crear la cuenta. Con esa cuenta ya puedes iniciar sesión. Si el correo ya tiene cuenta, inicia sesión con ella y acepta sin `displayName` ni `password`. Las variables opcionales `INVITATIONS_ACCEPT_URL` e `INVITATIONS_TIME_TO_LIVE` están en el README.

Los adjuntos de tickets (VD-S2-05) se guardan en `backend/data/storage` (excluido de Git). Para empezar sin archivos, borra esa carpeta con el backend parado; si recreas la base de datos con `docker compose down -v`, bórrala también, porque los archivos que queden ya no tendrán fila. La variable opcional `VERNUDESK_STORAGE_ROOT` cambia la ubicación (README). Los PDF de la base de conocimientos van al mismo sitio. El backend los indexa en segundo plano cada 5 segundos; `KNOWLEDGE_INDEXING_ENABLED=false` lo desactiva (ADR-0010).

Para que la indexación termine, el backend necesita calcular los embeddings con Gemini en su nivel gratuito (ADR-0011, VD-047):

1. En [Google AI Studio](https://aistudio.google.com/apikey), crea una clave de API en un proyecto **sin cuenta de facturación**. Así no puede generar cargos: si se agota la cuota gratuita, Google responde con un error, no con una factura.
2. Escríbela en `.env` como `GEMINI_API_KEY=` y vuelve a importar las variables antes de arrancar el backend.

Sin clave, el backend arranca y avisa una vez en el registro, y los documentos quedan en «pendiente» hasta que la configures. La misma clave sirve para el chat del asistente (ADR-0013); sin ella, el asistente no está disponible. Usa **solo datos de demostración**: Google puede usar lo que recibe su nivel gratuito. No pegues la clave en ningún otro sitio ni la subas a Git.

Para dar de alta una organización (VD-S1-04, [ADR-0008](adr/0008-alta-de-organizaciones-por-el-operador.md)), inicia sesión en Swagger UI con `operator@demo.vernudesk.test` y usa la sección **Platform**: `POST /api/platform/organizations` con `{"slug":"acme","name":"Acme Support"}` devuelve el `id` de la organización (ya `ACTIVE`, sin miembros); `POST /api/platform/organizations/{organizationId}/first-admin-invitation` con `{"email":"…","role":"OWNER"}` (u `ADMIN`) devuelve una sola vez el `token` y el `acceptUrl`, que se acepta como cualquier otra invitación. Mientras la organización no tenga un `OWNER` ni un `ADMIN` activos, una nueva primera invitación revoca la anterior; después responde `409`. El operador recibe `404` si intenta leer la organización o sus miembros.

## 3. Arrancar el frontend

Abre **una tercera terminal PowerShell** en la raíz del repositorio:

```powershell
Set-Location frontend
npm ci
npm start
```

`npm ci` instala las dependencias según `package-lock.json` (incluida la fuente Geist); en arranques posteriores puedes omitirlo si no cambiaron las dependencias. Deja la terminal abierta y visita `http://localhost:4200/`. El servidor de desarrollo reenvía `/api` al backend en `http://localhost:8080` (`frontend/proxy.conf.json`), así que arranca primero el backend. Inicia sesión con una cuenta de demostración, por ejemplo `agent@demo.vernudesk.test`; para probar una invitación, abre en el navegador el `acceptUrl` que devuelve la API.

La interfaz abre en el idioma del navegador (español si es cualquier `es-*`, si no inglés). Se cambia en el menú de la cuenta o, antes de entrar, con «English | Español» bajo el formulario; la elección se guarda en el navegador y la página se recarga (ADR-0012).

## Detener los servicios

Pulsa `Ctrl+C` en las terminales del backend y del frontend. Para detener PostgreSQL sin borrar sus datos, vuelve a la raíz del repositorio y ejecuta:

```powershell
docker compose stop
```

La aplicación Angular ofrece login, selección de organización y aceptación de invitaciones (VD-S1-09), y dentro de cada organización el Application Shell (VD-S1-10) con Home, Members e Invitations según el rol; desde Invitations, un `OWNER` o `ADMIN` puede invitar y copiar el enlace sin usar Swagger. El backend expone la salud técnica y los endpoints de autenticación (`/api/auth/*`, ADR-0005), y los de organizaciones e invitaciones; las cuentas nuevas se crean aceptando una invitación (VD-S1-08) y, para empezar, se usan los datos de demostración de la sección 2. Con el perfil `local` la cookie de sesión no es `Secure`, porque se usa HTTP. La interfaz de identidad corresponde al Sprint 1.
