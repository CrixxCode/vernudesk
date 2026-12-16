# ADR-0007: Aceptación de invitaciones y contexto RLS sin membresía

- **Fecha:** 2026-12-16
- **Estado:** Aceptado (opciones aprobadas por el responsable el 2026-12-16; VD-037). Implementado en `VD-S1-08`.
- **Decisiones relacionadas:** VD-011 (invitaciones en lugar de autorregistro), VD-025 (RLS), VD-033 y [ADR-0005](0005-autenticacion-web-con-sesion-y-csrf.md) (sesión y CSRF), [ADR-0003](0003-roles-de-base-de-datos-y-rls.md) (contexto de organización), [ADR-0004](0004-modelo-de-identidad-y-organizaciones.md) (modelo de invitaciones; dejaba abierta la localización de la invitación al aceptar), [ADR-0006](0006-catalogo-rbac-y-matriz-de-permisos.md) (quién invita a quién). Pendiente relacionado: P-3 (correo).

## Contexto

`organizations.organization_invitations` tiene RLS: sin el contexto de la organización no se ve ninguna fila. Quien acepta una invitación todavía no es miembro, así que la regla general de AGENTS.md («fijar el contexto solo tras validar la membresía») impide encontrar la invitación. ADR-0004 lo dejó abierto para `VD-S1-08`.

Además, aún no hay correo saliente (Sprint 5, P-3): el enlace con el token no puede enviarse por email, y por tanto nadie comprueba que el invitado controle la dirección.

## Decisión

1. **El token sustituye a la membresía como credencial, solo para aceptar.** El enlace lleva el identificador de la organización y el token. El backend:
   - descarta antes de tocar la base de datos un token con formato imposible (43 caracteres base64url);
   - fija el contexto de **esa** organización, dentro de una transacción;
   - busca la invitación por `organization_id` **y** `token_hash`, bloqueando la fila (`SELECT … FOR UPDATE`);
   - exige estado `PENDING`, que no haya caducado y que la organización esté `ACTIVE`.

   Cualquier fallo (token desconocido, organización equivocada o inexistente, invitación aceptada, revocada o caducada, organización no activa) responde el mismo `404` con un *detail* fijo, y la transacción se revierte. Este es el único punto del código en el que se fija el contexto sin una membresía (`InvitationAcceptance.findUsable`).
2. **Endpoints públicos con CSRF:** `POST /api/invitations/preview` y `POST /api/invitations/accept`. El token va en el cuerpo, nunca en la URL de la API. En el enlace para el navegador va en el fragmento (`#organization=…&token=…`), que los navegadores no envían al servidor.
3. **Cuenta existente:** si una cuenta usa el correo invitado, la petición debe venir de su sesión (`401` sin sesión, `403` con otra cuenta). **Cuenta nueva:** si no existe, el invitado elige nombre y contraseña y se crea la cuenta mediante el contrato público `identity.AccountRegistration`. Con una sesión de otra cuenta, `403`.
4. **Entrega provisional:** `POST /api/organizations/{id}/invitations` devuelve el token y el enlace **una sola vez**; en la base de datos solo queda el SHA-256 del token. Quien invita comparte el enlace por su cuenta.
5. **Un solo uso:** la fila bloqueada pasa a `ACCEPTED` en la misma transacción que crea o reactiva la membresía. Una membresía desactivada se reactiva con el rol invitado.

## Alternativas consideradas

| Alternativa | Por qué no se eligió |
|---|---|
| Función SQL `SECURITY DEFINER` que busque solo por `token_hash` | El dueño de las tablas también está sometido a RLS (`FORCE`), así que la función tendría que fijar el contexto o saltarse RLS: más SQL y más superficie que revisar. El enlace sí quedaría sin `organizationId`. |
| Política RLS adicional que permita leer invitaciones por hash | Una política no puede comprobar el token sin exponer las filas a cualquier consulta del rol de aplicación. |
| Mostrar el token solo en el log local | No permite usar invitaciones fuera del perfil `local` hasta tener correo. |
| Adelantar un correo SMTP mínimo | Adelanta el Sprint 5 y obliga a decidir el proveedor (P-3). |
| Aceptar solo con cuentas existentes | Deja VD-011 a medias: no habría forma de crear cuentas hasta el Sprint 5. |

## Consecuencias

**Positivas:** VD-011 completo sin adelantar el correo; RLS sigue activo en todas las consultas de la aceptación; la invitación solo es legible con el token correcto y en su organización; un solo uso garantizado por bloqueo de fila y estado.

**Negativas / riesgos aceptados (hasta el Sprint 5):**
- **Nadie verifica que el invitado controle el correo.** Quien tenga el enlace puede crear la cuenta global de esa dirección. Se cierra cuando el enlace se envíe por correo y deje de devolverse a quien invita (VD-037).
- Quien invita ve el token. Puede revocar o reemitir la invitación, pero no acceder a más datos de los que ya tiene.
- `accountExists` en la vista previa revela a quien tiene el token si la dirección ya tiene cuenta; lo necesita la interfaz para pedir el inicio de sesión.
- AGENTS.md recoge la excepción a la regla de contexto RLS; cualquier otro uso del contexto sin membresía requiere un ADR nuevo.

## Validación

`InvitationIntegrationTests` (20): token visible una sola vez y solo su hash en la base de datos; permisos por rol (`AGENT`/`CUSTOMER` `403`, no miembro `404`, `ADMIN` no invita ni revoca `ADMIN`, nadie invita `OWNER`); invitación pendiente duplicada `409` y caducada sustituida; miembro activo `409`; revocación y revocación cruzada entre organizaciones; cuenta nueva que después inicia sesión; un solo uso; caducada; token u organización equivocados con la misma respuesta; organización no activa; cuenta existente sin sesión o con otra sesión; misma cuenta `AGENT` en A y `CUSTOMER` en B; reactivación; validación de nombre y contraseña sin efectos; CSRF.
