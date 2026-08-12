CREATE TABLE friend_activities (
    id BIGSERIAL PRIMARY KEY,
    actor_profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL,
    rating_id BIGINT REFERENCES ratings(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_friend_activities_rating UNIQUE (rating_id)
);

CREATE INDEX idx_friend_activities_actor_profile_id_id_desc
    ON friend_activities (actor_profile_id, id DESC);
