# Módulo Identity

## Responsabilidad
Identidad global de personas, credenciales, proveedores de autenticación, perfiles globales, sesiones, dispositivos y eventos de autenticación.

## Tablas
`users`, `user_profiles`, `user_auth_identities`, `user_password_credentials`, `user_mfa_methods` (futuro), `user_sessions`, `user_devices`, `auth_events`.

## Reglas
- Un usuario es global y puede tener membresías en varias organizaciones.
- Email normalizado y verificación deben tener reglas únicas explícitas.
- El proveedor de autenticación se identifica por `(provider, provider_subject)`.
- Contraseñas solo como hash fuerte con algoritmo y parámetros actualizables; nunca en texto plano.
- Tokens de sesión almacenados como hash cuando sean bearer secrets.
- Revocar sesiones al cambiar credenciales o detectar riesgo según política.
- 2FA se contempla en el modelo, pero se implementa después del MVP.
- No guardar secretos MFA sin cifrado/gestor adecuado.

## Seguridad y auditoría
Registrar eventos de acceso relevantes con IP/user-agent minimizados y retención definida. Los eventos sensibles se correlacionan con `audit.audit_events` cuando corresponda.
