-- VD-S1-05: password credentials for email and password sign-in (ADR-0005).
-- Runs as the owner role; table privileges for the runtime role come from V2.

-- One password per account, stored only as a hash. The hash keeps the encoder id prefix of
-- Spring Security's DelegatingPasswordEncoder (for example "{bcrypt}..."), so the algorithm
-- can change later without a migration. The CHECK rejects values without that prefix, which
-- guards against storing a plain-text password by mistake.
-- Global like identity.users: sign-in happens before any organization is known, so no RLS.
CREATE TABLE identity.user_password_credentials (
    user_id             uuid         NOT NULL,
    password_hash       varchar(255) NOT NULL,
    password_changed_at timestamptz  NOT NULL DEFAULT now(),
    created_at          timestamptz  NOT NULL DEFAULT now(),
    updated_at          timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_password_credentials PRIMARY KEY (user_id),
    CONSTRAINT fk_user_password_credentials_user FOREIGN KEY (user_id) REFERENCES identity.users (id),
    CONSTRAINT ck_user_password_credentials_hash CHECK (password_hash ~ '^\{[a-z0-9]+\}.+')
);
