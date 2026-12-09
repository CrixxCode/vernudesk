# Módulo Assistant / AI

## Responsabilidad
Conversaciones persistentes, asistentes por rol, proveedores/modelos, prompts versionados, RAG, citas, feedback, consumo, límites y trazabilidad técnica.

## Tablas
`ai_providers`, `ai_models`, `ai_provider_configurations`, `ai_assistant_types`, `ai_organization_settings`, `ai_prompt_templates`, `ai_prompt_versions`, `ai_prompt_overrides`, `ai_conversations`, `ai_messages`, `ai_message_retrievals`, `ai_message_citations`, `ai_message_feedback`, `ai_usage_records`, `ai_usage_limits`, `ai_usage_periods`, `ai_execution_runs`, `ai_execution_steps`, `ai_execution_errors`.

## Reglas
- Tipos iniciales: CUSTOMER y AGENT; SPECIALIZED extensible.
- Conversaciones con título, historial, archivado y eliminación.
- Contexto: knowledge, ticket seleccionado y conversación actual.
- Un proveedor activo inicialmente; arquitectura multi-proveedor.
- Configuración por organización: personalidad, tono e instrucciones.
- Prompts versionados; overrides controlados y auditables.
- Trazar modelo, prompt, fragmentos, puntuaciones y citas.
- Registrar tokens, latencia, costo estimado y usuario/tenant.
- Límites globales, por organización y usuario con período.
- Feedback útil/no útil, motivo y comentario opcional.
- La IA propone; la aplicación de cambios requiere aprobación humana.
- Minimizar datos sensibles en ejecución, errores y logs.
- Referencias a secretos mediante secret manager, nunca API keys en claro.
