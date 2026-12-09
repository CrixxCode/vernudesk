# ADR-0005 — Autenticación web con sesión de servidor, cookie y CSRF

- **Fecha:** 2026-12-09
- **Estado:** Aceptado (estrategia aprobada por el responsable el 2026-12-09; implementado en `VD-S1-05`)
- **Decisiones relacionadas:** VD-033, que resuelve P-1 y sustituye a VD-018; VD-017; VD-010; VD-011. Persistencia: VD-032.

## Contexto

`VD-S1-05` requiere inicio y cierre de sesión. VD-018 recomendaba sesiones de servidor con cookie y CSRF en lugar de un JWT propio, pero no estaba ratificada (P-1). La interfaz es una sola aplicación Angular (VD-014) y no hay requisitos de clientes móviles ni de terceros que consuman la API. No hay autorregistro: las cuentas y sus contraseñas se crean al aceptar una invitación (VD-011, `VD-S1-08`).

## Decisión

1. **Sesión de servidor (`HttpSession`) identificada por una cookie:**
   - la cookie es `HttpOnly` y `SameSite=Lax`;
   - es `Secure` por defecto (`SESSION_COOKIE_SECURE=true`); solo el perfil `local` la desactiva, porque usa HTTP;
   - la sesión caduca tras 30 minutos de inactividad.
2. **Endpoints JSON del módulo `identity`:**

   | Método y ruta | Acceso | Resultado |
   |---|---|---|
   | `GET /api/auth/csrf` | Público | `200 {headerName, token}` y cookie `XSRF-TOKEN` |
   | `POST /api/auth/login` `{email, password}` | Público, con CSRF | `200 {id, email, displayName}`; `401` problema genérico; `400` si la petición no es válida |
   | `GET /api/auth/me` | Sesión | `200 {id, email, displayName}`; `401` sin sesión |
   | `POST /api/auth/logout` | Sesión, con CSRF | `204`; invalida la sesión y retira el token CSRF |

   Los errores se devuelven como *problem details* (RFC 9457) y sin trazas internas.
3. **CSRF con el patrón de cookie de Angular:**
   - el token viaja en la cookie `XSRF-TOKEN`, que el cliente puede leer, y el cliente lo devuelve en la cabecera `X-XSRF-TOKEN`;
   - el token no va enmascarado: no se refleja en respuestas comprimidas junto a secretos, salvo en `GET /api/auth/csrf`.
4. **Tras un inicio de sesión correcto** se cambia el identificador de sesión, para evitar la fijación de sesión, y se rota el token CSRF.
5. **Respuesta única ante fallos:** un correo desconocido, una contraseña incorrecta, una cuenta desactivada, una cuenta sin contraseña y una contraseña de más de 72 bytes reciben la misma respuesta `401` («Invalid email or password.»). En todos los casos se ejecuta el codificador, para que la duración tampoco revele qué cuentas existen.
6. **Contraseñas:**
   - se guardan en `identity.user_password_credentials` (`V4`) con `DelegatingPasswordEncoder`. Hoy usa bcrypt, y el prefijo `{id}` permite cambiar de algoritmo sin migración;
   - una restricción `CHECK` rechaza valores sin ese prefijo;
   - el correo se normaliza (sin espacios en los extremos y en minúsculas) antes de buscar la cuenta.
7. **La sesión no guarda roles ni permisos.** El principal solo contiene la identidad global. La organización, la membresía y el permiso se validan en cada petición (`VD-S1-07`).
8. **Denegación por defecto:** solo son públicos `GET /actuator/health`, `GET /api/auth/csrf` y `POST /api/auth/login`. El resto de `/api/**` exige sesión y cualquier otra ruta se rechaza.
9. **Topología:** Angular llamará a la API desde el mismo origen mediante el proxy de desarrollo de Angular (`VD-S1-09`). La configuración de despliegue queda pendiente del proveedor de *hosting*.

## Alternativas consideradas

- **JWT propio (access y refresh):** descartada; habría que implementar emisión, rotación y revocación, y decidir dónde guardar el token en el navegador.
- **Proveedor externo OIDC (Keycloak, Auth0…):** descartada para el MVP; añade infraestructura y no aporta valor mientras no haya SSO.
- **`formLogin` de Spring con redirecciones:** descartada; una SPA necesita respuestas JSON y códigos de estado, no redirecciones.
- **Sesiones en base de datos (Spring Session JDBC):** pospuesta; las sesiones y dispositivos persistentes están fuera del Sprint 1 (P-11). Con sesiones en memoria, reiniciar el backend cierra todas las sesiones y no se puede escalar horizontalmente sin sesiones compartidas.
- **Argon2:** pospuesta; requiere la dependencia Bouncy Castle. `DelegatingPasswordEncoder` permite migrar más adelante.

## Consecuencias

- **Positivas:** el navegador nunca maneja secretos legibles por JavaScript salvo el token CSRF; el cierre de sesión es efectivo de inmediato; la configuración es estándar en Spring Security.
- **Negativas y riesgos:**
  - **Fuerza bruta:** no hay limitación de intentos ni bloqueo de cuentas. Las columnas `failed_attempts` y `locked_until` del diseño de datos no se crearon. Pendiente para el endurecimiento (Sprint 6) o antes de exponer el sistema.
  - **Auditoría:** no se registran eventos de acceso (`auth_events`), porque el módulo `audit` está pendiente (P-16).
  - **Sesiones en memoria:** no sobreviven a un reinicio.
  - **Despliegue:** debe usar HTTPS para que la cookie `Secure` funcione. `SESSION_COOKIE_SECURE=false` solo es aceptable en local.
  - **Cambio de contraseña:** cuando exista, debe invalidar las demás sesiones de la cuenta.

## Validación

`AuthenticationIntegrationTests` (12 pruebas):

- inicio de sesión correcto y sesión utilizable, correo normalizado y cambio del identificador de sesión;
- la misma respuesta `401`, sin crear sesión, en los cinco tipos de fallo;
- `403` sin token CSRF en el inicio y en el cierre de sesión, y `400` ante una petición no válida;
- `401` en formato *problem details* sin sesión, y denegación de las rutas fuera de `/api`;
- el cierre de sesión invalida la sesión;
- los hashes llevan el prefijo `{bcrypt}` y se rechaza una contraseña en texto plano;
- flujo HTTP real: cookie de sesión `HttpOnly`, `SameSite=Lax` y `Secure`; rotación del token CSRF (el anterior deja de valer); `401` después de cerrar sesión.
