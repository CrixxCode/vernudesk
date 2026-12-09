# Módulo Knowledge

## Responsabilidad
Artículos, PDF, colecciones, categorías, versiones, traducciones, permisos, procesamiento RAG, embeddings, búsqueda híbrida y feedback.

## Tablas
`knowledge_collections`, `knowledge_categories`, `knowledge_tags`, `knowledge_documents`, `knowledge_document_translations`, `knowledge_document_versions`, `knowledge_document_team_access`, `knowledge_document_tag_assignments`, `knowledge_sources`, `knowledge_processing_jobs`, `knowledge_processing_attempts`, `knowledge_chunks`, `knowledge_embeddings`, `knowledge_article_feedback`, `knowledge_ticket_relations`.

## Reglas
- Visibilidad: CUSTOMER_SHARED, INTERNAL, TEAM_RESTRICTED.
- Publicación: DRAFT, PUBLISHED, ARCHIVED.
- Versiones inmutables; publicar apunta a una versión.
- Contenido de artículo estructurado en JSONB con validación de esquema en aplicación.
- PDF binario en storage privado; DB guarda metadatos y referencia.
- Traducciones relacionadas por documento e idioma.
- Procesamiento asíncrono persistente, reintentos y errores por intento.
- Chunk registra versión, página/sección y metadata.
- Embedding registra proveedor/modelo/versión/dimensiones.
- Búsqueda híbrida full-text + vector; filtrar tenant y visibilidad antes de devolver resultados.
- Feedback USEFUL/NOT_USEFUL.
- Vincular documentos a tickets y crear borradores desde resoluciones.
