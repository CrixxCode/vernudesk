-- LOCAL DEVELOPMENT ONLY. Never run this script outside the local Compose database: it creates
-- accounts with a password published in the repository. It is not a Flyway migration and it
-- is not in initdb/, so nothing runs it automatically (see docs/ARRANQUE_LOCAL.md).
--
-- Demo data (every account uses the password VernuDesk-Demo-2026):
--   organization  slug "demo", "Demo Organization", ACTIVE
--   owner@demo.vernudesk.test       "Demo Owner"       OWNER of demo
--   admin@demo.vernudesk.test       "Demo Admin"       ADMIN of demo
--   agent@demo.vernudesk.test       "Demo Agent"       AGENT of demo and CUSTOMER of harbor
--   customer@demo.vernudesk.test    "Demo Customer"    CUSTOMER of demo
--   operator@demo.vernudesk.test    "Demo Operator"    PLATFORM_OPERATOR, no membership (VD-023)
--   organization  slug "harbor", "Harbor Demo", ACTIVE: a second organization, to show that
--   nothing crosses between organizations (the assistant included)
--   owner@harbor.vernudesk.test     "Harbor Owner"     OWNER of harbor
--   customer@harbor.vernudesk.test  "Harbor Customer"  CUSTOMER of harbor
--
-- Each organization gets a small published knowledge base (articles, some internal and some
-- shared with customers), queued for indexing: with GEMINI_API_KEY the backend indexes them
-- in a few seconds; without it they wait as "pending". The texts are fictional demo content in
-- Spanish, with one article in English; they are what the assistant answers from in the demo.
--
-- Run it as the owner role after the backend has applied the migrations (it needs V10). It is
-- idempotent: running it again keeps the same rows and resets passwords, roles, statuses and
-- the demo articles; an article whose title, text, visibility or publication changed (or whose
-- indexing failed) is restored and indexed again, the others are left as they are. Fixed UUID
-- v7 identifiers (VD-027) keep it idempotent; email or slug collisions with other rows, or
-- another active owner in a demo organization, make it fail and roll back instead of
-- overwriting them.

BEGIN;

-- Global accounts and passwords (no RLS on identity tables). The hash is bcrypt with the
-- DelegatingPasswordEncoder prefix (ADR-0005); every demo account shares it.
INSERT INTO identity.users (id, email_normalized, display_name, status) VALUES
    ('01a25d37-0766-7060-ad79-c19839a64977', 'owner@demo.vernudesk.test', 'Demo Owner', 'ACTIVE'),
    ('01a25d08-b68d-77d2-a68d-de74f6806032', 'admin@demo.vernudesk.test', 'Demo Admin', 'ACTIVE'),
    ('01a25d37-0767-71dc-b558-657213327da8', 'agent@demo.vernudesk.test', 'Demo Agent', 'ACTIVE'),
    ('01a25d37-0768-7f7f-9f6a-2a7f80b4a349', 'customer@demo.vernudesk.test', 'Demo Customer', 'ACTIVE'),
    ('01a25d37-0769-721c-a267-abaf777b6145', 'operator@demo.vernudesk.test', 'Demo Operator', 'ACTIVE'),
    ('01a2a570-8a97-7949-803a-8d13d824214d', 'owner@harbor.vernudesk.test', 'Harbor Owner', 'ACTIVE'),
    ('01a2a570-8a98-70b6-8a45-f91f23ed0a3a', 'customer@harbor.vernudesk.test', 'Harbor Customer', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO identity.user_password_credentials (user_id, password_hash)
SELECT id, '{bcrypt}$2a$10$9NH4s//oNrvAxaQc8cTGNOm6AKU3ZBlHH63y449v09MsVwO653/Fi'
FROM (VALUES
    ('01a25d37-0766-7060-ad79-c19839a64977'::uuid),
    ('01a25d08-b68d-77d2-a68d-de74f6806032'::uuid),
    ('01a25d37-0767-71dc-b558-657213327da8'::uuid),
    ('01a25d37-0768-7f7f-9f6a-2a7f80b4a349'::uuid),
    ('01a25d37-0769-721c-a267-abaf777b6145'::uuid),
    ('01a2a570-8a97-7949-803a-8d13d824214d'::uuid),
    ('01a2a570-8a98-70b6-8a45-f91f23ed0a3a'::uuid)
) AS demo(id)
ON CONFLICT (user_id) DO UPDATE
    SET password_hash = EXCLUDED.password_hash,
        password_changed_at = now(),
        updated_at = now();

-- Platform role (VD-023). Only the owner role can grant it until P-5 decides the mechanism.
INSERT INTO organizations.platform_user_roles (user_id, role_id)
SELECT '01a25d37-0769-721c-a267-abaf777b6145', id
FROM organizations.roles
WHERE scope = 'PLATFORM' AND code = 'PLATFORM_OPERATOR'
ON CONFLICT (user_id, role_id) DO NOTHING;

-- Organization tables force RLS even for the owner role: bind the organization context for
-- this transaction only, as the backend does (ADR-0003).
SELECT set_config('app.current_organization_id', '01a25d08-b68e-7c42-b1c9-7b919407a02e', true);

INSERT INTO organizations.organizations (id, slug, name, status)
VALUES ('01a25d08-b68e-7c42-b1c9-7b919407a02e', 'demo', 'Demo Organization', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO organizations.organization_memberships (organization_id, user_id, role, status) VALUES
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0766-7060-ad79-c19839a64977', 'OWNER', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d08-b68d-77d2-a68d-de74f6806032', 'ADMIN', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0767-71dc-b558-657213327da8', 'AGENT', 'ACTIVE'),
    ('01a25d08-b68e-7c42-b1c9-7b919407a02e', '01a25d37-0768-7f7f-9f6a-2a7f80b4a349', 'CUSTOMER', 'ACTIVE')
ON CONFLICT (organization_id, user_id) DO UPDATE
    SET role = EXCLUDED.role,
        status = 'ACTIVE',
        updated_at = now();

-- Knowledge base of the demo organization. The articles are published and queued for indexing; the
-- indexing queue has no RLS (ADR-0010).
WITH seed (id, visibility, title, body) AS (VALUES
    ('01a29ebe-3651-713c-a270-8637d655f344'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Restablecer la contraseña$title$, $body$Si olvidaste tu contraseña, en la pantalla de acceso elige «¿Olvidaste tu contraseña?» y escribe el correo de tu cuenta. Te enviaremos un enlace que vale durante 30 minutos; si caduca, pide otro desde la misma pantalla.

Si recuerdas tu contraseña y solo quieres cambiarla, abre Ajustes → Seguridad y elige «Cambiar contraseña». La nueva contraseña debe tener al menos 12 caracteres. Al cambiarla se cierran las sesiones abiertas en tus otros dispositivos.

Si el correo no llega en unos minutos, revisa la carpeta de spam y comprueba que escribiste la dirección con la que te invitaron. Si sigue sin llegar, abre una solicitud desde el portal.$body$),
    ('01a2a53f-0e4a-7b4c-aebd-600e8b7e95d5'::uuid, 'INTERNAL', $title$Credenciales filtradas: procedimiento interno$title$, $body$Si un cliente informa de que sus credenciales se filtraron, trátalo como un incidente de seguridad aunque parezca improbable. Asígnate el ticket, pon la prioridad en High y añade una nota interna con lo que contó el cliente. Después llama al ingeniero de guardia en lugar de escribirle un correo.

No pidas nunca al cliente que envíe contraseñas, tokens ni capturas de pantalla que los muestren. El cliente debe restablecer su contraseña desde la pantalla de acceso, y el equipo revoca sus sesiones abiertas.$body$),
    ('01a2a53f-12ad-7a73-b1f3-6c3977a55206'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Facturación y facturas$title$, $body$Las facturas se emiten el primer día hábil de cada mes y se envían por correo al contacto de facturación de la organización. Solo el propietario puede cambiar ese contacto, desde Configuración → Facturación; el cambio se aplica a partir de la siguiente factura.

Si una factura no llega, revisa la carpeta de spam y después abre una solicitud indicando el mes.$body$),
    ('01a2a570-8a99-7df4-96f5-1f2f7ac2a866'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Política de reembolsos$title$, $body$Puedes pedir el reembolso de una suscripción mensual o anual durante los 14 días naturales siguientes al cobro. Pasado ese plazo no se reembolsa el periodo en curso, pero puedes cancelar la renovación en cualquier momento desde Configuración → Facturación y conservarás el acceso hasta el final del periodo pagado.

Para pedir un reembolso, abre una solicitud desde el portal con el número de la factura y el motivo. El dinero vuelve al mismo medio de pago en un plazo de 5 a 10 días hábiles, según el banco.

Los cargos por usuarios adicionales añadidos a mitad de mes no se reembolsan, pero dejan de cobrarse en la siguiente factura si eliminas a esos usuarios.$body$),
    ('01a2a570-8a9d-732e-a9a0-b60d112a5f08'::uuid, 'INTERNAL', $title$Reembolsos fuera de plazo (interno)$title$, $body$Un agente puede aprobar un reembolso fuera del plazo de 14 días solo si el cobro tiene menos de 30 días y el cliente no ha usado el servicio en ese periodo, o si el cobro fue un error nuestro (por ejemplo, un cargo duplicado). En los demás casos, ofrece un crédito para la siguiente factura en lugar del reembolso.

Todo reembolso fuera de plazo necesita la aprobación del responsable de soporte antes de comunicarlo al cliente. Déjala registrada en una nota interna del ticket, con el importe y el motivo. No prometas el reembolso al cliente hasta tener la aprobación.$body$),
    ('01a2a570-8a9a-7f70-a6bb-599664aca8f4'::uuid, 'INTERNAL', $title$Escalado de incidencias críticas$title$, $body$Una incidencia es crítica cuando el servicio no funciona para varios clientes a la vez, cuando hay riesgo de pérdida de datos o cuando afecta a la seguridad. En esos casos no esperes a la revisión diaria de la bandeja.

Pasos: pon la prioridad en High, asígnate el ticket y escribe en una nota interna qué falla, desde cuándo y a cuántos clientes afecta. Avisa en el canal de incidentes del equipo y llama por teléfono al ingeniero de guardia. Mientras dure la incidencia, actualiza al cliente al menos cada 60 minutos con una respuesta pública, aunque no haya novedades.

Al resolverla, deja en el ticket un resumen con la causa, la solución y lo que se hará para que no se repita, y enlaza los tickets relacionados.$body$),
    ('01a2a570-8a9b-7f13-ba6c-15085d583e3c'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Horario y canales de soporte$title$, $body$El equipo de soporte atiende de lunes a viernes, de 8:00 a 18:00 (hora de Bogotá), excepto los festivos nacionales. Puedes abrir solicitudes desde el portal a cualquier hora; las que lleguen fuera del horario se atienden el siguiente día hábil.

Tiempos de primera respuesta habituales: prioridad High, 4 horas hábiles; Medium, 1 día hábil; Low, 3 días hábiles. Son objetivos, no garantías contractuales.

Para seguir una solicitud, abre «Mis solicitudes» en el portal: allí verás su estado y las respuestas del equipo. Las respuestas por correo no se añaden a la solicitud; responde siempre desde el portal.$body$),
    ('01a2a570-8a9c-7e6a-8cfe-9f7c4e0aa25d'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Exporting your account data$title$, $body$Owners and admins can export the organization's data at any time from Settings → Data → Export. Choose what to include (requests, comments and help articles) and the format: CSV files in a ZIP archive or a single JSON file.

The export runs in the background. When it is ready, you get an email with a download link that works for 24 hours; after that, start a new export. Attachments are not included in the archive; each request lists the names of its files.

Customers cannot export the organization's data, but they can download a copy of their own requests from My requests → Download.$body$)
), upserted AS (
    INSERT INTO knowledge.knowledge_documents AS d
        (id, organization_id, document_type, title, body, visibility, publication_status, created_by_membership_id)
    SELECT s.id, '01a25d08-b68e-7c42-b1c9-7b919407a02e', 'ARTICLE', s.title, s.body, s.visibility, 'PUBLISHED',
           (SELECT m.id FROM organizations.organization_memberships m
            WHERE m.organization_id = '01a25d08-b68e-7c42-b1c9-7b919407a02e' AND m.user_id = '01a25d37-0766-7060-ad79-c19839a64977')
    FROM seed s
    ON CONFLICT (id) DO UPDATE
        SET title = EXCLUDED.title,
            body = EXCLUDED.body,
            visibility = EXCLUDED.visibility,
            publication_status = 'PUBLISHED',
            indexing_status = 'PENDING',
            indexing_error = NULL,
            indexed_at = NULL,
            indexing_generation = d.indexing_generation + 1,
            updated_at = now()
        WHERE (d.title, d.body, d.visibility, d.publication_status)
                  IS DISTINCT FROM (EXCLUDED.title, EXCLUDED.body, EXCLUDED.visibility, 'PUBLISHED')
           OR d.indexing_status = 'FAILED'
    RETURNING d.organization_id, d.id, d.indexing_generation
), stale_chunks AS (
    -- The chunks (and, by cascade, the vectors) of a restored article are out of date (VD-048).
    DELETE FROM knowledge.knowledge_chunks c
    USING upserted u
    WHERE c.organization_id = u.organization_id AND c.document_id = u.id
)
INSERT INTO knowledge.indexing_jobs (organization_id, document_id, generation)
SELECT organization_id, id, indexing_generation FROM upserted
ON CONFLICT (document_id) DO UPDATE
    SET generation = EXCLUDED.generation, attempts = 0, available_at = now(), locked_until = NULL,
        updated_at = now();

-- The second organization, its members and its knowledge base. The context is set again: it is per
-- transaction, and now names the second organization.
SELECT set_config('app.current_organization_id', '01a2a570-8a96-7853-8064-721dcee54359', true);

INSERT INTO organizations.organizations (id, slug, name, status)
VALUES ('01a2a570-8a96-7853-8064-721dcee54359', 'harbor', 'Harbor Demo', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
    SET status = 'ACTIVE',
        updated_at = now();

INSERT INTO organizations.organization_memberships (organization_id, user_id, role, status) VALUES
    ('01a2a570-8a96-7853-8064-721dcee54359', '01a2a570-8a97-7949-803a-8d13d824214d', 'OWNER', 'ACTIVE'),
    ('01a2a570-8a96-7853-8064-721dcee54359', '01a2a570-8a98-70b6-8a45-f91f23ed0a3a', 'CUSTOMER', 'ACTIVE'),
    -- The same account has a different role in each organization (ADR-0004).
    ('01a2a570-8a96-7853-8064-721dcee54359', '01a25d37-0767-71dc-b558-657213327da8', 'CUSTOMER', 'ACTIVE')
ON CONFLICT (organization_id, user_id) DO UPDATE
    SET role = EXCLUDED.role,
        status = 'ACTIVE',
        updated_at = now();

WITH seed (id, visibility, title, body) AS (VALUES
    ('01a2a570-8a9e-76f7-9b21-b9bde343a8dc'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Política de reembolsos$title$, $body$En Harbor puedes pedir el reembolso de un envío no entregado durante los 30 días siguientes a la fecha prevista de entrega. El reembolso se hace siempre como saldo a favor en tu cuenta, nunca en dinero, y se aplica automáticamente al siguiente envío.

Para pedirlo, abre una solicitud con el número de seguimiento y el código de devolución HB-30.$body$),
    ('01a2a570-8aa0-7685-b4ad-a27c44af5560'::uuid, 'SHARED_WITH_CUSTOMERS', $title$Seguimiento de envíos$title$, $body$Cada envío tiene un número de seguimiento de 12 dígitos que aparece en la confirmación del pedido. Escríbelo en la página Seguimiento para ver dónde está el paquete y la fecha prevista de entrega.

Si el estado no cambia en 72 horas, abre una solicitud con el número de seguimiento y revisaremos el envío con el transportista.$body$),
    ('01a2a570-8a9f-72c0-99af-e13039491893'::uuid, 'INTERNAL', $title$Acceso de emergencia al almacén$title$, $body$Fuera del horario del almacén, el acceso de emergencia lo autoriza solo el jefe de turno de Harbor, por teléfono. Registra en una nota interna del ticket quién lo autorizó y a qué hora. Nunca compartas con clientes los procedimientos de acceso al almacén.$body$)
), upserted AS (
    INSERT INTO knowledge.knowledge_documents AS d
        (id, organization_id, document_type, title, body, visibility, publication_status, created_by_membership_id)
    SELECT s.id, '01a2a570-8a96-7853-8064-721dcee54359', 'ARTICLE', s.title, s.body, s.visibility, 'PUBLISHED',
           (SELECT m.id FROM organizations.organization_memberships m
            WHERE m.organization_id = '01a2a570-8a96-7853-8064-721dcee54359' AND m.user_id = '01a2a570-8a97-7949-803a-8d13d824214d')
    FROM seed s
    ON CONFLICT (id) DO UPDATE
        SET title = EXCLUDED.title,
            body = EXCLUDED.body,
            visibility = EXCLUDED.visibility,
            publication_status = 'PUBLISHED',
            indexing_status = 'PENDING',
            indexing_error = NULL,
            indexed_at = NULL,
            indexing_generation = d.indexing_generation + 1,
            updated_at = now()
        WHERE (d.title, d.body, d.visibility, d.publication_status)
                  IS DISTINCT FROM (EXCLUDED.title, EXCLUDED.body, EXCLUDED.visibility, 'PUBLISHED')
           OR d.indexing_status = 'FAILED'
    RETURNING d.organization_id, d.id, d.indexing_generation
), stale_chunks AS (
    -- The chunks (and, by cascade, the vectors) of a restored article are out of date (VD-048).
    DELETE FROM knowledge.knowledge_chunks c
    USING upserted u
    WHERE c.organization_id = u.organization_id AND c.document_id = u.id
)
INSERT INTO knowledge.indexing_jobs (organization_id, document_id, generation)
SELECT organization_id, id, indexing_generation FROM upserted
ON CONFLICT (document_id) DO UPDATE
    SET generation = EXCLUDED.generation, attempts = 0, available_at = now(), locked_until = NULL,
        updated_at = now();

COMMIT;
