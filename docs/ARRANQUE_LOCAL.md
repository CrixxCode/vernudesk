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

La base de datos se ejecuta en segundo plano y escucha en `127.0.0.1:5433` por defecto. `docker compose ps` debe mostrar el servicio `database` como `healthy`. En el primer arranque, `docker/postgres/initdb/10-create-roles.sh` crea los roles `vernudesk_owner` y `vernudesk_app` ([ADR-0003](adr/0003-roles-de-base-de-datos-y-rls.md)). No cambies las contraseñas de `.env` después de crear el volumen sin actualizar también las almacenadas en PostgreSQL.

## 2. Arrancar el backend

Abre **otra terminal PowerShell** en la raíz del repositorio. Importa las variables de `.env` a esa terminal y arranca Spring Boot con el perfil `local`:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^(DB_[A-Z_]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
Set-Location backend
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
```

Deja esta terminal abierta. Comprueba `http://localhost:8080/actuator/health` en el navegador: el estado general y el componente `db` deben ser `UP`. Flyway aplica automáticamente las migraciones pendientes al iniciar, con el rol dueño; el backend se conecta con el rol de aplicación.

## 3. Arrancar el frontend

Abre **una tercera terminal PowerShell** en la raíz del repositorio:

```powershell
Set-Location frontend
npm ci
npm start
```

`npm ci` instala las dependencias según `package-lock.json`; en arranques posteriores puedes omitirlo si no cambiaron las dependencias. Deja la terminal abierta y visita `http://localhost:4200/`.

## Detener los servicios

Pulsa `Ctrl+C` en las terminales del backend y del frontend. Para detener PostgreSQL sin borrar sus datos, vuelve a la raíz del repositorio y ejecuta:

```powershell
docker compose stop
```

La aplicación Angular aún es un esqueleto y no consume la API; el backend expone la salud técnica y los endpoints de autenticación (`/api/auth/*`, ADR-0005), pero todavía no hay forma de crear cuentas con contraseña (llegará con las invitaciones, VD-S1-08). Con el perfil `local` la cookie de sesión no es `Secure`, porque se usa HTTP. La interfaz de identidad corresponde al Sprint 1.
