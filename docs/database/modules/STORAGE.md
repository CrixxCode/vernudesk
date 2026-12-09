# Módulo Storage

## Responsabilidad
Registro común de metadatos de objetos privados, independiente de las relaciones de negocio.

## Tabla
`stored_objects`.

## Datos principales
Tenant opcional, proveedor, bucket, object key, nombre original, MIME, tamaño, checksum SHA-256, referencia de cifrado, estado de análisis y ciclo de vida.

## Reglas
- Binarios fuera de PostgreSQL.
- Buckets/containers privados; no exponer object keys como URL pública.
- URL firmada de corta duración después de autorización de negocio.
- Validar tamaño, MIME real, extensión y checksum.
- Antivirus/malware scanning según tipo de archivo y riesgo.
- Cifrado en tránsito y reposo.
- Relación específica por módulo: `ticket_attachments`, versiones de conocimiento, exportaciones, etc.
- La eliminación debe borrar objeto y referencia según política; contemplar reintentos y reconciliación.
