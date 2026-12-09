# Backups y recuperación ante desastres

## Objetivos iniciales aprobados

| Indicador | Objetivo |
|---|---|
| RPO | 1 hora |
| RTO | 4 horas |

RPO es la pérdida máxima de datos tolerada medida en tiempo. RTO es el tiempo objetivo para restaurar el servicio. Son objetivos de diseño, no garantías hasta que la infraestructura y las pruebas los demuestren.

## Estrategia recomendada

- Backups base automatizados.
- Archivado continuo de WAL para PITR.
- Copias cifradas y aisladas de la cuenta/entorno principal.
- Monitoreo de fallos de backup y de retraso de WAL.
- Política de retención de backups separada de la retención de negocio.
- Procedimientos de restauración documentados.
- Pruebas periódicas de restauración en un entorno aislado.
- Verificación de integridad, extensiones, roles, esquemas, políticas RLS y objetos externos.

## PITR

Debe ser posible restaurar PostgreSQL a un punto dentro de la ventana cubierta por backup base y WAL. La disponibilidad real depende de almacenamiento, configuración y monitoreo.

## Archivos y servicios externos

La recuperación no se limita a PostgreSQL. Definir versionado/replicación del object storage, backups de configuración, secretos, índices vectoriales regenerables y colas/outbox persistentes.

## Pruebas

- Restauración completa.
- Validación de conteos y checksums.
- Prueba de acceso tenant-scoped con RLS.
- Verificación de workers/outbox tras recuperación.
- Reconciliación de objetos y metadatos.
- Simulación cronometrada para comprobar RTO.
- Ejercicio de pérdida de datos para medir RPO.

## Runbook mínimo

1. Declarar incidente y asignar responsable.
2. Determinar punto objetivo de recuperación.
3. Restaurar en entorno aislado.
4. Validar esquema, migraciones y datos.
5. Validar object storage y secretos.
6. Reabrir tráfico progresivamente.
7. Reconciliar eventos/outbox/jobs para evitar duplicados.
8. Documentar tiempos, pérdida observada y acciones correctivas.
