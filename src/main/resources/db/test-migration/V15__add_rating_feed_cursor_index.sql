CREATE INDEX idx_ratings_created_at_id_desc
    ON ratings (created_at DESC, id DESC);
