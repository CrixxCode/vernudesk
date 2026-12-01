# Arranque local de VernuDesk

Estas instrucciones usan PowerShell en Windows. Ejecuta cada bloque desde la raíz del repositorio (`vernudesk/`), salvo cuando se indique otra carpeta. Necesitas Docker Desktop en marcha, JDK 21 y una versión de Node.js compatible con Angular 22 (`^22.22.3`, `^24.15.0` o `>=26.0.0`). El proyecto incluye Maven Wrapper; no necesitas instalar Maven por separado.

## 1. Preparar y arrancar PostgreSQL

La primera vez, crea `.env` a partir de la plantilla y escribe una contraseña local en `DB_PASSWORD`, sin comillas. Si ya tienes `.env`, conserva ese archivo y su contraseña: está excluido de Git.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
docker compose up -d --wait
docker compose ps
```

La base de datos se ejecuta en segundo plano y escucha en `127.0.0.1:5433` por defecto. `docker compose ps` debe mostrar el servicio `database` como `healthy`. No cambies la contraseña del archivo `.env` después de crear el volumen sin actualizar también la contraseña almacenada en PostgreSQL.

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

Deja esta terminal abierta. Comprueba `http://localhost:8080/actuator/health` en el navegador: el estado general y el componente `db` deben ser `UP`. Flyway aplica automáticamente las migraciones pendientes al iniciar.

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

La aplicación Angular aún es un esqueleto y no consume la API; el backend solo expone la salud técnica. La interfaz de identidad corresponde al Sprint 1.
