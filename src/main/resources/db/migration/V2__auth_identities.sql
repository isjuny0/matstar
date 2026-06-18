CREATE TABLE auth_identities (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id),
    provider VARCHAR(30) NOT NULL,
    provider_subject VARCHAR(200) NOT NULL,
    provider_email VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_auth_identities_provider_subject UNIQUE (provider, provider_subject),
    CONSTRAINT uk_auth_identities_profile_provider UNIQUE (profile_id, provider)
);

CREATE INDEX idx_auth_identities_profile_id ON auth_identities (profile_id);
