# Diccionario de datos — catálogo preliminar

> Este catálogo contiene 99 tablas candidatas. Los campos listados son los principales para orientar el modelo lógico; no constituyen todavía DDL definitivo. Los tipos, longitudes, nulabilidad, índices y restricciones deben cerrarse antes de generar migraciones.

## Convenciones generales

- PK de entidades principales: `id UUID` (UUID v7 generado por aplicación o por función nativa si la versión PostgreSQL objetivo lo soporta).
- Tablas tenant-scoped: `organization_id UUID NOT NULL`, salvo excepción documentada.
- Fechas: `TIMESTAMPTZ`; importes estimados: `NUMERIC`; estados: `VARCHAR` más `CHECK` o catálogo según dominio.
- JSONB solo para metadatos/configuración/contenido flexible, no para sustituir relaciones normalizadas.
- Relaciones tenant-scoped: preferir `UNIQUE (organization_id, id)` y FK compuesta `(organization_id, foreign_id)`.

## Esquema `identity`

### `users`
Identidad global de cada persona; no pertenece a un tenant.

**Columnas principales:** id UUID PK; email_normalized CITEXT/ VARCHAR UNIQUE (si el email es el identificador principal); display_name; status; created_at; updated_at.

### `user_profiles`
Información global del perfil de usuario.

**Columnas principales:** user_id UUID PK/FK; first_name; last_name; avatar_object_id UUID NULL; locale; timezone; profile_data JSONB.

### `user_auth_identities`
Identidades vinculadas a proveedores de autenticación; email/password inicialmente.

**Columnas principales:** id UUID PK; user_id UUID FK; provider; provider_subject; email_at_provider; verified_at; UNIQUE(provider, provider_subject).

### `user_password_credentials`
Credenciales de contraseña y metadatos de rotación; nunca almacenar contraseñas en claro.

**Columnas principales:** user_id UUID PK/FK; password_hash; password_changed_at; failed_attempts; locked_until.

### `user_mfa_methods`
Métodos MFA/2FA; estructura prevista, implementación posterior al MVP.

**Columnas principales:** id UUID PK; user_id UUID FK; method_type; secret_reference/encrypted_payload; verified_at; status. FUTURO.

### `user_sessions`
Sesiones persistentes, expiración, revocación y metadatos de sesión.

**Columnas principales:** id UUID PK; user_id UUID FK; created_at; last_seen_at; expires_at; revoked_at; device_id UUID NULL; metadata JSONB.

### `user_devices`
Dispositivos reconocidos o asociados a sesiones.

**Columnas principales:** id UUID PK; user_id UUID FK; device_fingerprint_hash; display_name; first_seen_at; last_seen_at; trusted_at NULL.

### `auth_events`
Eventos de autenticación, accesos y resultados de seguridad.

**Columnas principales:** id UUID PK; user_id UUID NULL; event_type; outcome; occurred_at; ip_address INET NULL; user_agent; correlation_id UUID; metadata JSONB.

## Esquema `authorization`

### `roles`
Catálogo RBAC con ámbito PLATFORM u ORGANIZATION; roles organizacionales predefinidos en el MVP.

**Columnas principales:** id UUID PK; scope PLATFORM|ORGANIZATION; code; name; is_system; UNIQUE(scope, code).

### `permissions`
Permisos atómicos separados por ámbito.

**Columnas principales:** id UUID PK; scope; code; description; UNIQUE(scope, code).

### `role_permissions`
Relación entre roles y permisos del mismo ámbito.

**Columnas principales:** role_id UUID FK; permission_id UUID FK; PK(role_id, permission_id). Validar que ambos scopes coincidan.

### `platform_user_roles`
Asignación de roles globales de plataforma a usuarios.

**Columnas principales:** user_id UUID FK; role_id UUID FK (scope PLATFORM); granted_by UUID; granted_at; PK(user_id, role_id).

## Esquema `organizations`

### `organizations`
Tenant, slug, estado, propietario actual y datos principales.

**Columnas principales:** id UUID PK; slug UNIQUE; name; status PENDING|ACTIVE|SUSPENDED|ARCHIVED|PENDING_DELETION; owner_user_id UUID; ticket_code_prefix; logo_object_id NULL; primary_color; secondary_color; created_at; deleted_at NULL.

### `organization_settings`
Configuración de idioma, zona horaria y preferencias de organización.

**Columnas principales:** organization_id UUID PK/FK; locale; timezone; settings JSONB; updated_at.

### `organization_feature_flags`
Funcionalidades habilitadas por organización.

**Columnas principales:** organization_id UUID; feature_key; enabled; config JSONB; PK(organization_id, feature_key).

### `organization_memberships`
Relación usuario-organización, rol, estado y perfil laboral opcional.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; role_id UUID; status; job_title NULL; display_name NULL; work_phone NULL; timezone NULL; joined_at NULL; UNIQUE(organization_id,user_id); UNIQUE(organization_id,id).

### `organization_invitations`
Invitaciones de miembros y su ciclo de vida.

**Columnas principales:** id UUID PK; organization_id UUID; email_normalized; role_id UUID; invited_by_membership_id UUID; token_hash; expires_at; accepted_at NULL; status.

### `organization_ownership_transfers`
Solicitudes y registro de transferencias de propiedad.

**Columnas principales:** id UUID PK; organization_id UUID; from_user_id UUID; to_user_id UUID; requested_by UUID; status; requested_at; completed_at NULL.

### `support_teams`
Equipos internos de soporte.

**Columnas principales:** id UUID PK; organization_id UUID; name; description; is_active; UNIQUE(organization_id,id).

### `support_team_memberships`
Membresías de agentes en equipos; un agente puede pertenecer a varios equipos.

**Columnas principales:** organization_id UUID; team_id UUID; membership_id UUID; joined_at; PK(team_id,membership_id); UNIQUE(organization_id,team_id,membership_id).

### `external_companies`
Empresas externas a las que pertenecen clientes.

**Columnas principales:** id UUID PK; organization_id UUID; name; external_reference NULL; status; UNIQUE(organization_id,id).

### `customers`
Clientes individuales asociados a una organización.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID NULL; company_id UUID NULL; name; email; phone NULL; status; UNIQUE(organization_id,id).

### `customer_company_memberships`
Relación de clientes individuales con empresas externas.

**Columnas principales:** organization_id UUID; customer_id UUID; company_id UUID; role_label NULL; PK(customer_id,company_id).

### `organization_sequences`
Contadores transaccionales para códigos legibles, por ejemplo ACME-1042.

**Columnas principales:** organization_id UUID; sequence_key; prefix; next_value BIGINT; updated_at; PK(organization_id,sequence_key).

### `organization_domains`
Dominios y subdominios personalizados; capacidad futura, no requisito MVP.

**Columnas principales:** id UUID PK; organization_id UUID; domain; verification_status; verified_at NULL; is_primary; FUTURO.

## Esquema `tickets`

### `tickets`
Ticket principal con UUID, código legible, solicitante, asignación, prioridad y estado.

**Columnas principales:** id UUID PK; organization_id UUID; ticket_code; requester_customer_id UUID; created_by_user_id UUID NULL; status_id UUID; type_id UUID; category_id UUID NULL; subcategory_id UUID NULL; priority LOW|MEDIUM|HIGH|URGENT; assigned_team_id UUID NULL; assigned_agent_membership_id UUID NULL; subject; description; version BIGINT; created_at; updated_at; UNIQUE(organization_id,ticket_code); UNIQUE(organization_id,id).

### `ticket_statuses`
Catálogo de estados predefinidos, preparado para ampliación futura.

**Columnas principales:** id UUID PK; organization_id UUID NULL (NULL=catálogo del sistema); code; label; is_terminal; is_reopenable; sort_order.

### `ticket_types`
Catálogo de consulta, incidente, solicitud de servicio y problema.

**Columnas principales:** id UUID PK; code CONSULTATION|INCIDENT|SERVICE_REQUEST|PROBLEM; label; is_active.

### `ticket_categories`
Categorías principales.

**Columnas principales:** id UUID PK; organization_id UUID; name; description NULL; is_active.

### `ticket_subcategories`
Subcategorías dependientes de una categoría.

**Columnas principales:** id UUID PK; organization_id UUID; category_id UUID; name; is_active; UNIQUE(organization_id,id).

### `ticket_tags`
Etiquetas de clasificación.

**Columnas principales:** id UUID PK; organization_id UUID; name; color NULL; UNIQUE(organization_id,name).

### `ticket_tag_assignments`
Asignación múltiple de etiquetas a tickets.

**Columnas principales:** organization_id UUID; ticket_id UUID; tag_id UUID; PK(ticket_id,tag_id).

### `ticket_comments`
Comentarios públicos e internos.

**Columnas principales:** id UUID PK; organization_id UUID; ticket_id UUID; author_membership_id UUID NULL; visibility PUBLIC|INTERNAL; body; created_at; edited_at NULL.

### `ticket_events`
Historial de cambios relevantes del ticket.

**Columnas principales:** id UUID PK; organization_id UUID; ticket_id UUID; actor_user_id UUID NULL; event_type; previous_values JSONB NULL; new_values JSONB NULL; correlation_id UUID; occurred_at.

### `ticket_assignments`
Historial de asignaciones a equipos y agentes.

**Columnas principales:** id UUID PK; organization_id UUID; ticket_id UUID; team_id UUID NULL; agent_membership_id UUID NULL; assigned_by UUID NULL; assigned_at; unassigned_at NULL.

### `ticket_relations`
Relaciones entre tickets, incluyendo duplicados.

**Columnas principales:** organization_id UUID; source_ticket_id UUID; target_ticket_id UUID; relation_type RELATED|DUPLICATE_OF; created_by UUID; created_at; PK(source_ticket_id,target_ticket_id,relation_type).

### `ticket_attachments`
Relación de adjuntos con objetos privados del esquema storage.

**Columnas principales:** id UUID PK; organization_id UUID; ticket_id UUID; stored_object_id UUID; uploaded_by UUID; created_at.

## Esquema `knowledge`

### `knowledge_collections`
Colecciones de la base de conocimientos.

**Columnas principales:** id UUID PK; organization_id UUID; name; description NULL; visibility; is_active.

### `knowledge_categories`
Categorías y subcategorías mediante jerarquía parent_id.

**Columnas principales:** id UUID PK; organization_id UUID; parent_id UUID NULL; name; sort_order; is_active.

### `knowledge_tags`
Etiquetas de documentos.

**Columnas principales:** id UUID PK; organization_id UUID; name; UNIQUE(organization_id,name).

### `knowledge_documents`
Identidad lógica de artículos, PDF y fuentes extensibles.

**Columnas principales:** id UUID PK; organization_id UUID; collection_id UUID NULL; category_id UUID NULL; document_type ARTICLE|PDF|EXTERNAL; visibility CUSTOMER_SHARED|INTERNAL|TEAM_RESTRICTED; publication_status DRAFT|PUBLISHED|ARCHIVED; source_id UUID NULL; created_by UUID; current_version_id UUID NULL.

### `knowledge_document_translations`
Relación entre documentos y sus traducciones por idioma.

**Columnas principales:** id UUID PK; organization_id UUID; document_id UUID; language_code; translated_document_id UUID; UNIQUE(document_id,language_code).

### `knowledge_document_versions`
Versiones inmutables del contenido estructurado y metadatos de publicación.

**Columnas principales:** id UUID PK; organization_id UUID; document_id UUID; version_number INT; structured_content JSONB; plain_text TEXT NULL; stored_object_id UUID NULL; created_by UUID; created_at; UNIQUE(document_id,version_number).

### `knowledge_document_team_access`
Acceso restringido a equipos específicos.

**Columnas principales:** organization_id UUID; document_id UUID; team_id UUID; PK(document_id,team_id).

### `knowledge_document_tag_assignments`
Asignación de etiquetas a documentos.

**Columnas principales:** organization_id UUID; document_id UUID; tag_id UUID; PK(document_id,tag_id).

### `knowledge_sources`
Metadatos de origen para documentos y fuentes externas futuras.

**Columnas principales:** id UUID PK; organization_id UUID; source_type; source_uri NULL; provider_metadata JSONB; sync_state; last_synced_at NULL.

### `knowledge_processing_jobs`
Trabajos asíncronos de extracción, segmentación e indexación.

**Columnas principales:** id UUID PK; organization_id UUID; document_version_id UUID; status; attempt_count; max_attempts; next_attempt_at NULL; last_error_code NULL; idempotency_key UNIQUE; created_at; completed_at NULL.

### `knowledge_processing_attempts`
Intentos, errores y resultados de cada ejecución de procesamiento.

**Columnas principales:** id UUID PK; organization_id UUID; job_id UUID; attempt_number; started_at; finished_at NULL; status; error_details JSONB NULL.

### `knowledge_chunks`
Fragmentos con versión, página/sección y metadatos.

**Columnas principales:** id UUID PK; organization_id UUID; document_version_id UUID; chunk_index; content TEXT; page_number INT NULL; section_path TEXT NULL; metadata JSONB; UNIQUE(document_version_id,chunk_index).

### `knowledge_embeddings`
Vectores asociados a fragmentos, con modelo y versión de embedding.

**Columnas principales:** id UUID PK; organization_id UUID; chunk_id UUID; embedding_model; embedding_version; dimensions INT; embedding VECTOR(N); created_at; UNIQUE(chunk_id,embedding_model,embedding_version).

### `knowledge_article_feedback`
Valoraciones útil/no útil de artículos.

**Columnas principales:** id UUID PK; organization_id UUID; document_id UUID; document_version_id UUID; user_id UUID; rating USEFUL|NOT_USEFUL; comment NULL; created_at.

### `knowledge_ticket_relations`
Vínculos documento-ticket y borradores derivados de resoluciones.

**Columnas principales:** id UUID PK; organization_id UUID; document_id UUID; ticket_id UUID; relation_type LINKED|DRAFT_FROM_RESOLUTION; created_by UUID; created_at.

## Esquema `assistant`

### `ai_providers`
Catálogo de proveedores de modelos.

**Columnas principales:** id UUID PK; code UNIQUE; name; status; capabilities JSONB.

### `ai_models`
Modelos disponibles y sus capacidades.

**Columnas principales:** id UUID PK; provider_id UUID; model_code; capabilities JSONB; context_window INT NULL; is_active.

### `ai_provider_configurations`
Configuración activa del proveedor/modelo y referencia segura a secretos.

**Columnas principales:** id UUID PK; provider_id UUID; model_id UUID; environment; secret_reference; is_active; config JSONB; no guardar API keys en claro.

### `ai_assistant_types`
Tipos cliente, agente y tipos especializados futuros.

**Columnas principales:** id UUID PK; code CUSTOMER|AGENT|SPECIALIZED; name; is_active.

### `ai_organization_settings`
Personalidad, tono e instrucciones controladas por organización.

**Columnas principales:** organization_id UUID PK; assistant_type_id UUID; personality; tone; custom_instructions TEXT; settings JSONB.

### `ai_prompt_templates`
Plantillas por tipo de asistente y propósito.

**Columnas principales:** id UUID PK; assistant_type_id UUID; code; description; is_active; UNIQUE(assistant_type_id,code).

### `ai_prompt_versions`
Versiones inmutables de prompts y sus metadatos.

**Columnas principales:** id UUID PK; template_id UUID; version_number INT; prompt_body TEXT; variables_schema JSONB; created_at; UNIQUE(template_id,version_number).

### `ai_prompt_overrides`
Personalizaciones controladas por organización.

**Columnas principales:** id UUID PK; organization_id UUID; prompt_version_id UUID; override_body TEXT; status; approved_by UUID NULL.

### `ai_conversations`
Conversaciones persistentes con título, estado, archivo y eliminación lógica.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; assistant_type_id UUID; selected_ticket_id UUID NULL; title; archived_at NULL; deleted_at NULL; created_at; updated_at.

### `ai_messages`
Mensajes de usuario y asistente con modelo y versión de prompt.

**Columnas principales:** id UUID PK; organization_id UUID; conversation_id UUID; role; content; model_id UUID NULL; prompt_version_id UUID NULL; status; token_input INT NULL; token_output INT NULL; created_at.

### `ai_message_retrievals`
Fragmentos recuperados y puntuaciones de RAG por mensaje.

**Columnas principales:** id UUID PK; organization_id UUID; message_id UUID; chunk_id UUID; retrieval_score NUMERIC; retrieval_rank INT; retrieval_metadata JSONB.

### `ai_message_citations`
Citas y referencias utilizadas en una respuesta.

**Columnas principales:** id UUID PK; organization_id UUID; message_id UUID; document_id UUID; document_version_id UUID; chunk_id UUID NULL; citation_label; citation_uri NULL.

### `ai_message_feedback`
Valoraciones útil/no útil, motivo y comentario opcional.

**Columnas principales:** id UUID PK; organization_id UUID; message_id UUID; user_id UUID; rating USEFUL|NOT_USEFUL; reason NULL; comment NULL.

### `ai_usage_records`
Solicitudes, tokens, latencia y costo estimado por organización/usuario.

**Columnas principales:** id UUID PK; organization_id UUID NULL; user_id UUID NULL; model_id UUID; request_id; input_tokens; output_tokens; latency_ms; estimated_cost NUMERIC; occurred_at.

### `ai_usage_limits`
Límites globales, por organización y usuario.

**Columnas principales:** id UUID PK; scope GLOBAL|ORGANIZATION|USER; organization_id UUID NULL; user_id UUID NULL; limit_type; max_value; period_type; is_active.

### `ai_usage_periods`
Períodos y agregados de consumo.

**Columnas principales:** id UUID PK; scope; organization_id UUID NULL; user_id UUID NULL; period_start; period_end; consumed_tokens; consumed_cost; request_count.

### `ai_execution_runs`
Ejecuciones técnicas del asistente.

**Columnas principales:** id UUID PK; organization_id UUID; conversation_id UUID NULL; message_id UUID NULL; status; started_at; finished_at NULL; correlation_id UUID.

### `ai_execution_steps`
Etapas de ejecución, incluyendo recuperación y generación.

**Columnas principales:** id UUID PK; organization_id UUID; run_id UUID; step_name; sequence_number; status; started_at; finished_at NULL; metrics JSONB.

### `ai_execution_errors`
Errores y datos técnicos minimizados de ejecuciones.

**Columnas principales:** id UUID PK; organization_id UUID; run_id UUID; step_id UUID NULL; error_code; sanitized_message; details JSONB; occurred_at.

## Esquema `communications`

### `communication_channels`
Catálogo extensible de canales.

**Columnas principales:** id UUID PK; code PORTAL|EMAIL|IN_APP|PUSH|SMS; enabled; metadata JSONB.

### `support_inboxes`
Bandejas/direcciones de soporte por organización.

**Columnas principales:** id UUID PK; organization_id UUID; email_address; display_name; provider_account_id UUID NULL; is_active; settings JSONB.

### `support_inbox_team_routes`
Reglas de enrutamiento de bandejas hacia equipos.

**Columnas principales:** id UUID PK; organization_id UUID; inbox_id UUID; team_id UUID; priority INT; routing_conditions JSONB.

### `email_provider_accounts`
Cuentas y configuración de proveedores de correo.

**Columnas principales:** id UUID PK; organization_id UUID; provider_code; secret_reference; status; settings JSONB; active flag.

### `inbound_email_messages`
Correos entrantes y metadatos de procesamiento.

**Columnas principales:** id UUID PK; organization_id UUID; inbox_id UUID; provider_message_id; sender_email; subject; received_at; processing_status; ticket_id UUID NULL; stored_object_id UUID NULL.

### `unverified_sender_requests`
Solicitudes de remitentes desconocidos pendientes de validación.

**Columnas principales:** id UUID PK; organization_id UUID; inbox_id UUID; sender_email; subject; message_reference; status PENDING_VALIDATION|APPROVED|REJECTED; received_at.

### `notification_templates`
Identidad lógica de plantillas multilingües.

**Columnas principales:** id UUID PK; organization_id UUID NULL; code; channel; language_code; is_system; is_active.

### `notification_template_versions`
Versiones de plantillas de correo y notificaciones.

**Columnas principales:** id UUID PK; template_id UUID; version_number INT; subject_template NULL; body_template; created_at; UNIQUE(template_id,version_number).

### `notification_preferences`
Preferencias por organización, usuario, evento y canal.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; event_code; channel; enabled; mandatory_override; UNIQUE(organization_id,user_id,event_code,channel).

### `notification_events`
Eventos de negocio que originan notificaciones.

**Columnas principales:** id UUID PK; organization_id UUID; event_code; resource_type; resource_id UUID; payload JSONB; occurred_at; correlation_id UUID.

### `notification_deliveries`
Entrega por destinatario y canal.

**Columnas principales:** id UUID PK; organization_id UUID; event_id UUID; recipient_user_id UUID NULL; recipient_address NULL; channel; status; provider_message_id NULL; idempotency_key UNIQUE.

### `notification_delivery_attempts`
Intentos, reintentos y errores de entrega.

**Columnas principales:** id UUID PK; organization_id UUID; delivery_id UUID; attempt_number; status; attempted_at; error_code NULL; error_message NULL.

### `notification_provider_events`
Webhooks y eventos reportados por proveedores.

**Columnas principales:** id UUID PK; organization_id UUID; delivery_id UUID NULL; provider_code; provider_event_id; event_type; payload JSONB; occurred_at.

### `in_app_notifications`
Centro interno persistente de notificaciones.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; group_id UUID NULL; event_id UUID NULL; title; body; read_at NULL; archived_at NULL; created_at.

### `notification_groups`
Agrupación de notificaciones relacionadas.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; group_key; latest_event_at; archived_at NULL.

### `notification_digests`
Resúmenes periódicos.

**Columnas principales:** id UUID PK; organization_id UUID; user_id UUID; channel; period_start; period_end; status; sent_at NULL.

### `outbox_events`
Transactional Outbox para publicación confiable e idempotente.

**Columnas principales:** id UUID PK; organization_id UUID NULL; aggregate_type; aggregate_id UUID; event_type; payload JSONB; occurred_at; published_at NULL; attempts; next_attempt_at NULL; idempotency_key UNIQUE.

### `communication_threads`
Modelo extensible de hilos bidireccionales futuros.

**Columnas principales:** id UUID PK; organization_id UUID; channel; external_thread_id NULL; ticket_id UUID NULL; status; metadata JSONB; extensible para conversación bidireccional.

## Esquema `audit`

### `audit_events`
Registro transversal append-only de operaciones relevantes de plataforma y organización.

**Columnas principales:** id UUID PK; organization_id UUID NULL; actor_user_id UUID NULL; actor_membership_id UUID NULL; actor_type; scope PLATFORM|ORGANIZATION; action; resource_type; resource_id UUID NULL; previous_values JSONB NULL; new_values JSONB NULL; metadata JSONB; correlation_id UUID; ip_address INET NULL; outcome; occurred_at.

## Esquema `governance`

### `retention_policies`
Políticas globales de retención por tipo de dato.

**Columnas principales:** id UUID PK; data_type; scope; retention_days; legal_hold_supported; is_active; effective_from.

### `organization_retention_overrides`
Ajustes organizacionales dentro de límites globales.

**Columnas principales:** id UUID PK; organization_id UUID; retention_policy_id UUID; retention_days; approved_by UUID; UNIQUE(organization_id,retention_policy_id).

### `privacy_requests`
Solicitudes de acceso, exportación, rectificación y eliminación.

**Columnas principales:** id UUID PK; organization_id UUID NULL; requester_user_id UUID NULL; request_type ACCESS|EXPORT|RECTIFICATION|ERASURE; status; requested_at; due_at NULL; resolved_at NULL.

### `privacy_request_events`
Historial de estados y acciones de solicitudes de privacidad.

**Columnas principales:** id UUID PK; request_id UUID; actor_user_id UUID NULL; event_type; details JSONB; occurred_at.

### `organization_deletion_requests`
Programación, período de recuperación y estado de eliminación de tenants.

**Columnas principales:** id UUID PK; organization_id UUID; requested_by UUID; scheduled_for; recovery_until; status; export_requested BOOLEAN; completed_at NULL.

### `data_purge_jobs`
Trabajos de purga controlada de datos y recursos derivados.

**Columnas principales:** id UUID PK; organization_id UUID NULL; data_type; scope_reference JSONB; status; scheduled_at; started_at NULL; completed_at NULL; attempts; last_error NULL.

### `data_export_jobs`
Trabajos asíncronos de exportación.

**Columnas principales:** id UUID PK; organization_id UUID; requested_by UUID; export_type; status; requested_at; completed_at NULL; expires_at NULL.

### `data_export_artifacts`
Metadatos de artefactos privados y enlaces temporales.

**Columnas principales:** id UUID PK; organization_id UUID; export_job_id UUID; stored_object_id UUID; checksum; expires_at; created_at.

## Esquema `storage`

### `stored_objects`
Registro común de metadatos de objetos privados almacenados fuera de PostgreSQL.

**Columnas principales:** id UUID PK; organization_id UUID NULL; storage_provider; bucket_name; object_key; original_filename; content_type; size_bytes; checksum_sha256; encryption_key_reference; scan_status; lifecycle_status; created_at; deleted_at NULL.


## Inventario compacto de las 99 tablas

| Esquema | Tabla | Responsabilidad |
| --- | --- | --- |
| identity | users | Identidad global de cada persona; no pertenece a un tenant. |
| identity | user_profiles | Información global del perfil de usuario. |
| identity | user_auth_identities | Identidades vinculadas a proveedores de autenticación; email/password inicialmente. |
| identity | user_password_credentials | Credenciales de contraseña y metadatos de rotación; nunca almacenar contraseñas en claro. |
| identity | user_mfa_methods | Métodos MFA/2FA; estructura prevista, implementación posterior al MVP. |
| identity | user_sessions | Sesiones persistentes, expiración, revocación y metadatos de sesión. |
| identity | user_devices | Dispositivos reconocidos o asociados a sesiones. |
| identity | auth_events | Eventos de autenticación, accesos y resultados de seguridad. |
| authorization | roles | Catálogo RBAC con ámbito PLATFORM u ORGANIZATION; roles organizacionales predefinidos en el MVP. |
| authorization | permissions | Permisos atómicos separados por ámbito. |
| authorization | role_permissions | Relación entre roles y permisos del mismo ámbito. |
| authorization | platform_user_roles | Asignación de roles globales de plataforma a usuarios. |
| organizations | organizations | Tenant, slug, estado, propietario actual y datos principales. |
| organizations | organization_settings | Configuración de idioma, zona horaria y preferencias de organización. |
| organizations | organization_feature_flags | Funcionalidades habilitadas por organización. |
| organizations | organization_memberships | Relación usuario-organización, rol, estado y perfil laboral opcional. |
| organizations | organization_invitations | Invitaciones de miembros y su ciclo de vida. |
| organizations | organization_ownership_transfers | Solicitudes y registro de transferencias de propiedad. |
| organizations | support_teams | Equipos internos de soporte. |
| organizations | support_team_memberships | Membresías de agentes en equipos; un agente puede pertenecer a varios equipos. |
| organizations | external_companies | Empresas externas a las que pertenecen clientes. |
| organizations | customers | Clientes individuales asociados a una organización. |
| organizations | customer_company_memberships | Relación de clientes individuales con empresas externas. |
| organizations | organization_sequences | Contadores transaccionales para códigos legibles, por ejemplo ACME-1042. |
| organizations | organization_domains | Dominios y subdominios personalizados; capacidad futura, no requisito MVP. |
| tickets | tickets | Ticket principal con UUID, código legible, solicitante, asignación, prioridad y estado. |
| tickets | ticket_statuses | Catálogo de estados predefinidos, preparado para ampliación futura. |
| tickets | ticket_types | Catálogo de consulta, incidente, solicitud de servicio y problema. |
| tickets | ticket_categories | Categorías principales. |
| tickets | ticket_subcategories | Subcategorías dependientes de una categoría. |
| tickets | ticket_tags | Etiquetas de clasificación. |
| tickets | ticket_tag_assignments | Asignación múltiple de etiquetas a tickets. |
| tickets | ticket_comments | Comentarios públicos e internos. |
| tickets | ticket_events | Historial de cambios relevantes del ticket. |
| tickets | ticket_assignments | Historial de asignaciones a equipos y agentes. |
| tickets | ticket_relations | Relaciones entre tickets, incluyendo duplicados. |
| tickets | ticket_attachments | Relación de adjuntos con objetos privados del esquema storage. |
| knowledge | knowledge_collections | Colecciones de la base de conocimientos. |
| knowledge | knowledge_categories | Categorías y subcategorías mediante jerarquía parent_id. |
| knowledge | knowledge_tags | Etiquetas de documentos. |
| knowledge | knowledge_documents | Identidad lógica de artículos, PDF y fuentes extensibles. |
| knowledge | knowledge_document_translations | Relación entre documentos y sus traducciones por idioma. |
| knowledge | knowledge_document_versions | Versiones inmutables del contenido estructurado y metadatos de publicación. |
| knowledge | knowledge_document_team_access | Acceso restringido a equipos específicos. |
| knowledge | knowledge_document_tag_assignments | Asignación de etiquetas a documentos. |
| knowledge | knowledge_sources | Metadatos de origen para documentos y fuentes externas futuras. |
| knowledge | knowledge_processing_jobs | Trabajos asíncronos de extracción, segmentación e indexación. |
| knowledge | knowledge_processing_attempts | Intentos, errores y resultados de cada ejecución de procesamiento. |
| knowledge | knowledge_chunks | Fragmentos con versión, página/sección y metadatos. |
| knowledge | knowledge_embeddings | Vectores asociados a fragmentos, con modelo y versión de embedding. |
| knowledge | knowledge_article_feedback | Valoraciones útil/no útil de artículos. |
| knowledge | knowledge_ticket_relations | Vínculos documento-ticket y borradores derivados de resoluciones. |
| assistant | ai_providers | Catálogo de proveedores de modelos. |
| assistant | ai_models | Modelos disponibles y sus capacidades. |
| assistant | ai_provider_configurations | Configuración activa del proveedor/modelo y referencia segura a secretos. |
| assistant | ai_assistant_types | Tipos cliente, agente y tipos especializados futuros. |
| assistant | ai_organization_settings | Personalidad, tono e instrucciones controladas por organización. |
| assistant | ai_prompt_templates | Plantillas por tipo de asistente y propósito. |
| assistant | ai_prompt_versions | Versiones inmutables de prompts y sus metadatos. |
| assistant | ai_prompt_overrides | Personalizaciones controladas por organización. |
| assistant | ai_conversations | Conversaciones persistentes con título, estado, archivo y eliminación lógica. |
| assistant | ai_messages | Mensajes de usuario y asistente con modelo y versión de prompt. |
| assistant | ai_message_retrievals | Fragmentos recuperados y puntuaciones de RAG por mensaje. |
| assistant | ai_message_citations | Citas y referencias utilizadas en una respuesta. |
| assistant | ai_message_feedback | Valoraciones útil/no útil, motivo y comentario opcional. |
| assistant | ai_usage_records | Solicitudes, tokens, latencia y costo estimado por organización/usuario. |
| assistant | ai_usage_limits | Límites globales, por organización y usuario. |
| assistant | ai_usage_periods | Períodos y agregados de consumo. |
| assistant | ai_execution_runs | Ejecuciones técnicas del asistente. |
| assistant | ai_execution_steps | Etapas de ejecución, incluyendo recuperación y generación. |
| assistant | ai_execution_errors | Errores y datos técnicos minimizados de ejecuciones. |
| communications | communication_channels | Catálogo extensible de canales. |
| communications | support_inboxes | Bandejas/direcciones de soporte por organización. |
| communications | support_inbox_team_routes | Reglas de enrutamiento de bandejas hacia equipos. |
| communications | email_provider_accounts | Cuentas y configuración de proveedores de correo. |
| communications | inbound_email_messages | Correos entrantes y metadatos de procesamiento. |
| communications | unverified_sender_requests | Solicitudes de remitentes desconocidos pendientes de validación. |
| communications | notification_templates | Identidad lógica de plantillas multilingües. |
| communications | notification_template_versions | Versiones de plantillas de correo y notificaciones. |
| communications | notification_preferences | Preferencias por organización, usuario, evento y canal. |
| communications | notification_events | Eventos de negocio que originan notificaciones. |
| communications | notification_deliveries | Entrega por destinatario y canal. |
| communications | notification_delivery_attempts | Intentos, reintentos y errores de entrega. |
| communications | notification_provider_events | Webhooks y eventos reportados por proveedores. |
| communications | in_app_notifications | Centro interno persistente de notificaciones. |
| communications | notification_groups | Agrupación de notificaciones relacionadas. |
| communications | notification_digests | Resúmenes periódicos. |
| communications | outbox_events | Transactional Outbox para publicación confiable e idempotente. |
| communications | communication_threads | Modelo extensible de hilos bidireccionales futuros. |
| audit | audit_events | Registro transversal append-only de operaciones relevantes de plataforma y organización. |
| governance | retention_policies | Políticas globales de retención por tipo de dato. |
| governance | organization_retention_overrides | Ajustes organizacionales dentro de límites globales. |
| governance | privacy_requests | Solicitudes de acceso, exportación, rectificación y eliminación. |
| governance | privacy_request_events | Historial de estados y acciones de solicitudes de privacidad. |
| governance | organization_deletion_requests | Programación, período de recuperación y estado de eliminación de tenants. |
| governance | data_purge_jobs | Trabajos de purga controlada de datos y recursos derivados. |
| governance | data_export_jobs | Trabajos asíncronos de exportación. |
| governance | data_export_artifacts | Metadatos de artefactos privados y enlaces temporales. |
| storage | stored_objects | Registro común de metadatos de objetos privados almacenados fuera de PostgreSQL. |