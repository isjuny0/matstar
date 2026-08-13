CREATE TABLE profiles (
    id BIGSERIAL PRIMARY KEY,
    nickname VARCHAR(30) NOT NULL,
    avatar_url VARCHAR(500),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE auth_identities (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id),
    provider VARCHAR(30) NOT NULL,
    provider_subject VARCHAR(200) NOT NULL,
    provider_email VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_auth_identities_provider_subject UNIQUE (provider, provider_subject),
    CONSTRAINT uk_auth_identities_profile_provider UNIQUE (profile_id, provider)
);

CREATE INDEX idx_auth_identities_profile_id ON auth_identities (profile_id);

CREATE TABLE restaurants (
    id BIGSERIAL PRIMARY KEY,
    provider VARCHAR(30) NOT NULL,
    provider_place_id VARCHAR(100) NOT NULL,
    name VARCHAR(150) NOT NULL,
    category VARCHAR(80),
    address VARCHAR(300),
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_restaurants_provider_place UNIQUE (provider, provider_place_id)
);

CREATE INDEX idx_restaurants_location ON restaurants (latitude, longitude);

CREATE TABLE restaurant_saves (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    restaurant_id BIGINT NOT NULL REFERENCES restaurants(id),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_restaurant_saves_profile_restaurant UNIQUE (profile_id, restaurant_id)
);

CREATE INDEX idx_restaurant_saves_profile_id_id_desc
    ON restaurant_saves (profile_id, id DESC);

CREATE TABLE ratings (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES profiles(id),
    restaurant_id BIGINT NOT NULL REFERENCES restaurants(id),
    score NUMERIC(2, 1) NOT NULL,
    review VARCHAR(100),
    visited_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ratings_user_restaurant UNIQUE (user_id, restaurant_id),
    CONSTRAINT ck_ratings_score_range CHECK (score >= 1.0 AND score <= 5.0),
    CONSTRAINT ck_ratings_score_half_step CHECK ((score * 2) = floor(score * 2))
);

CREATE INDEX idx_ratings_user_id ON ratings (user_id);
CREATE INDEX idx_ratings_restaurant_id ON ratings (restaurant_id);
CREATE INDEX idx_ratings_user_visited_at_id_desc ON ratings (user_id, visited_at DESC, id DESC);

CREATE TABLE prohibited_words (
    id BIGSERIAL PRIMARY KEY,
    word VARCHAR(100) NOT NULL,
    normalized_word VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_prohibited_words_normalized_word UNIQUE (normalized_word)
);

INSERT INTO prohibited_words (word, normalized_word) VALUES
    ('시발', '시발'),
    ('씨발', '씨발'),
    ('병신', '병신'),
    ('개새끼', '개새끼'),
    ('좆', '좆'),
    ('ㅅㅂ', 'ㅅㅂ'),
    ('ㅂㅅ', 'ㅂㅅ');

CREATE TABLE follows (
    follower_id BIGINT NOT NULL REFERENCES profiles(id),
    following_id BIGINT NOT NULL REFERENCES profiles(id),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accepted_at TIMESTAMP,
    PRIMARY KEY (follower_id, following_id),
    CONSTRAINT ck_follows_not_self CHECK (follower_id <> following_id)
);

CREATE TABLE invite_links (
    id BIGSERIAL PRIMARY KEY,
    inviter_id BIGINT NOT NULL REFERENCES profiles(id),
    token VARCHAR(120) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP,
    use_count INTEGER NOT NULL DEFAULT 0,
    max_uses INTEGER NOT NULL DEFAULT 10,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE blocks (
    blocker_id BIGINT NOT NULL REFERENCES profiles(id),
    blocked_id BIGINT NOT NULL REFERENCES profiles(id),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT ck_blocks_not_self CHECK (blocker_id <> blocked_id)
);

CREATE TABLE reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES profiles(id),
    target_type VARCHAR(30) NOT NULL,
    target_id BIGINT NOT NULL,
    reason VARCHAR(80) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    target_snapshot TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP
);

CREATE INDEX idx_reports_status ON reports (status);

CREATE TABLE idempotency_records (
    user_id BIGINT NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    request_hash VARCHAR(128) NOT NULL,
    response_body VARCHAR(4000),
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, idempotency_key)
);

CREATE INDEX idx_idempotency_records_expires_at ON idempotency_records (expires_at);

CREATE TABLE analytics_events (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT,
    name VARCHAR(100) NOT NULL,
    properties TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_analytics_events_name_created_at ON analytics_events (name, created_at);
