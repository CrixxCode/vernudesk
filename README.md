# VernuDesk

Base de desarrollo de VernuDesk: un backend Spring Boot y una aplicación Angular. El producto y su alcance se describen en [docs/VERNUDESK_CONTEXT.md](docs/VERNUDESK_CONTEXT.md). El [Sprint 0 está cerrado](docs/SPRINT_0_CIERRE.md); el trabajo vigente se registra en [CURRENT_SPRINT.md](CURRENT_SPRINT.md).

Para iniciar PostgreSQL, el backend y Angular en Windows, sigue la [guía de arranque local](docs/ARRANQUE_LOCAL.md).

## Requisitos locales

- JDK 21 y Maven Wrapper (incluido en `backend/`). El proyecto compila para Java 21.
- Node.js compatible con Angular 22 (`^22.22.3`, `^24.15.0` o `>=26.0.0`) y npm.
- Docker Engine con Docker Compose para PostgreSQL local.

## PostgreSQL local

Desde la raíz del repositorio, crear un archivo local de variables y definir una contraseña propia en `DB_PASSWORD` (sin comillas):

```powershell
Copy-Item .env.example .env
# Editar .env y escribir DB_PASSWORD=<contraseña local>
docker compose up -d --wait
```

Compose usa PostgreSQL 17.12 y publica el puerto `5433` solo en `127.0.0.1` (cambiable con `DB_PORT`). Los datos persisten en un volumen Docker. `.env` está excluido de Git; `.env.example` no contiene contraseña. La extensión pgvector se incorporará cuando se implemente la indexación RAG. Para detener la base sin borrar datos: `docker compose stop`. No usar `down -v` si se quieren conservar los datos.

## Backend

En PowerShell, desde la raíz, importar las variables de `.env` al proceso actual y arrancar el backend con el perfil `local`:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^(DB_[A-Z_]+)=(.*)$') {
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
    case "$key" in DB_NAME|DB_USER|DB_PORT|DB_PASSWORD) export "$key=$value";; esac
done < .env
cd backend
./mvnw test
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

La salud técnica se consulta en `http://localhost:8080/actuator/health`: el componente `db` debe estar `UP`. Al arrancar, Flyway aplica automáticamente `V1__bootstrap.sql`. Para comprobar su historial con los nombres de base y usuario predeterminados, desde la raíz:

```powershell
docker compose exec -T database psql -U vernudesk -d vernudesk -c 'SELECT version, description, success FROM flyway_schema_history'
```

La migración inicial solo comprueba el mecanismo; no crea tablas de negocio. Para ejecutar `mvnw test` basta con Docker Engine en marcha: Testcontainers inicia un PostgreSQL efímero, por lo que los tests no necesitan Compose ni `.env`. Las pruebas de arranque usan el perfil `test` sin base de datos; `PostgreSqlIntegrationTests` comprueba Flyway sobre el contenedor nuevo.

El backend contiene seis módulos: `identity`, `organizations`, `tickets`, `knowledge`, `assistant` y `communications`. El paquete raíz de cada módulo es su API pública; `internal` reserva la implementación privada. Spring Modulith verifica los límites y las dependencias permitidas. Todavía no hay contratos ni endpoints de negocio, tablas de negocio ni autenticación.

## Frontend

Desde `frontend/`:

```powershell
npm ci
npm start
```

Abrir `http://localhost:4200/`. Para comprobar la base Angular:

```powershell
npm run build
npm test -- --watch=false
```

La aplicación es una sola y todavía no consume la API. La estrategia de autenticación web sigue pendiente; por ello no se ha configurado un proxy, interceptor ni envío de credenciales.
