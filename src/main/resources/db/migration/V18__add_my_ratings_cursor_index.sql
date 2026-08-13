CREATE INDEX idx_ratings_user_visited_at_id_desc
    ON ratings (user_id, visited_at DESC, id DESC);
