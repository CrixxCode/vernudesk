# Diagramas entidad-relación — VernuDesk

Los diagramas son vistas conceptuales. Las relaciones y cardinalidades exactas deben validarse en el modelo lógico y DDL.

## 1. Identidad, organizaciones y autorización

```mermaid
erDiagram
    USERS ||--o{ ORGANIZATION_MEMBERSHIPS : joins
    ORGANIZATIONS ||--o{ ORGANIZATION_MEMBERSHIPS : has
    ROLES ||--o{ ORGANIZATION_MEMBERSHIPS : assigned
    USERS ||--o{ PLATFORM_USER_ROLES : receives
    ROLES ||--o{ PLATFORM_USER_ROLES : grants
    ROLES ||--o{ ROLE_PERMISSIONS : includes
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : maps
    ORGANIZATIONS ||--o{ SUPPORT_TEAMS : owns
    SUPPORT_TEAMS ||--o{ SUPPORT_TEAM_MEMBERSHIPS : has
    ORGANIZATION_MEMBERSHIPS ||--o{ SUPPORT_TEAM_MEMBERSHIPS : participates
    ORGANIZATIONS ||--o{ CUSTOMERS : serves
    EXTERNAL_COMPANIES ||--o{ CUSTOMER_COMPANY_MEMBERSHIPS : groups
    CUSTOMERS ||--o{ CUSTOMER_COMPANY_MEMBERSHIPS : belongs
```

## 2. Tickets

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ TICKETS : owns
    CUSTOMERS ||--o{ TICKETS : requests
    TICKET_STATUSES ||--o{ TICKETS : status
    TICKET_TYPES ||--o{ TICKETS : type
    SUPPORT_TEAMS ||--o{ TICKETS : assigned_team
    TICKETS ||--o{ TICKET_COMMENTS : has
    TICKETS ||--o{ TICKET_EVENTS : records
    TICKETS ||--o{ TICKET_ASSIGNMENTS : assignment_history
    TICKETS ||--o{ TICKET_TAG_ASSIGNMENTS : tagged
    TICKET_TAGS ||--o{ TICKET_TAG_ASSIGNMENTS : applied
    TICKETS ||--o{ TICKET_ATTACHMENTS : contains
    TICKETS ||--o{ TICKET_RELATIONS : related
```

## 3. Conocimiento y RAG

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ KNOWLEDGE_DOCUMENTS : owns
    KNOWLEDGE_COLLECTIONS ||--o{ KNOWLEDGE_DOCUMENTS : contains
    KNOWLEDGE_DOCUMENTS ||--o{ KNOWLEDGE_DOCUMENT_VERSIONS : versions
    KNOWLEDGE_DOCUMENT_VERSIONS ||--o{ KNOWLEDGE_CHUNKS : splits
    KNOWLEDGE_CHUNKS ||--o{ KNOWLEDGE_EMBEDDINGS : embeds
    KNOWLEDGE_DOCUMENTS ||--o{ KNOWLEDGE_DOCUMENT_TRANSLATIONS : translates
    KNOWLEDGE_DOCUMENTS ||--o{ KNOWLEDGE_ARTICLE_FEEDBACK : receives
    KNOWLEDGE_DOCUMENTS ||--o{ KNOWLEDGE_TICKET_RELATIONS : links
    KNOWLEDGE_PROCESSING_JOBS ||--o{ KNOWLEDGE_PROCESSING_ATTEMPTS : retries
```

## 4. Asistente IA

```mermaid
erDiagram
    AI_PROVIDERS ||--o{ AI_MODELS : offers
    AI_MODELS ||--o{ AI_PROVIDER_CONFIGURATIONS : configured
    AI_ASSISTANT_TYPES ||--o{ AI_CONVERSATIONS : type
    AI_CONVERSATIONS ||--o{ AI_MESSAGES : contains
    AI_PROMPT_TEMPLATES ||--o{ AI_PROMPT_VERSIONS : versions
    AI_MESSAGES ||--o{ AI_MESSAGE_RETRIEVALS : retrieves
    AI_MESSAGES ||--o{ AI_MESSAGE_CITATIONS : cites
    AI_MESSAGES ||--o{ AI_MESSAGE_FEEDBACK : receives
    AI_EXECUTION_RUNS ||--o{ AI_EXECUTION_STEPS : contains
    AI_EXECUTION_RUNS ||--o{ AI_EXECUTION_ERRORS : records
```

## 5. Comunicaciones

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ SUPPORT_INBOXES : owns
    SUPPORT_INBOXES ||--o{ SUPPORT_INBOX_TEAM_ROUTES : routes
    SUPPORT_INBOXES ||--o{ INBOUND_EMAIL_MESSAGES : receives
    INBOUND_EMAIL_MESSAGES ||--o| TICKETS : may_create
    NOTIFICATION_EVENTS ||--o{ NOTIFICATION_DELIVERIES : generates
    NOTIFICATION_DELIVERIES ||--o{ NOTIFICATION_DELIVERY_ATTEMPTS : attempts
    NOTIFICATION_DELIVERIES ||--o{ NOTIFICATION_PROVIDER_EVENTS : reports
    NOTIFICATION_TEMPLATES ||--o{ NOTIFICATION_TEMPLATE_VERSIONS : versions
    OUTBOX_EVENTS ||--o{ NOTIFICATION_EVENTS : publishes
```

## 6. Auditoría, gobierno y almacenamiento

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ AUDIT_EVENTS : scopes
    ORGANIZATIONS ||--o{ PRIVACY_REQUESTS : receives
    PRIVACY_REQUESTS ||--o{ PRIVACY_REQUEST_EVENTS : tracks
    ORGANIZATIONS ||--o{ DATA_EXPORT_JOBS : requests
    DATA_EXPORT_JOBS ||--o{ DATA_EXPORT_ARTIFACTS : produces
    STORED_OBJECTS ||--o{ TICKET_ATTACHMENTS : referenced_by
    STORED_OBJECTS ||--o{ DATA_EXPORT_ARTIFACTS : stores
```

## Reglas de lectura

- Las relaciones `organization_id` deben permanecer dentro del mismo tenant.
- `users` es global; el acceso a una organización se obtiene mediante una membresía.
- La pertenencia de un cliente a una empresa externa no concede visibilidad de tickets de otros clientes.
- Los documentos restringidos requieren validación de equipo además de visibilidad general.
- Los diagramas omiten tablas de soporte, catálogos y algunas relaciones de auditoría para mantener legibilidad.
