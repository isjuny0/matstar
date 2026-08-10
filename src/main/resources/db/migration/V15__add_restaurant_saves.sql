CREATE TABLE restaurant_saves (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    restaurant_id BIGINT NOT NULL REFERENCES restaurants(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_restaurant_saves_profile_restaurant UNIQUE (profile_id, restaurant_id)
);

CREATE INDEX idx_restaurant_saves_profile_id_id_desc
    ON restaurant_saves (profile_id, id DESC);
