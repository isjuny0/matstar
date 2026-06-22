ALTER TABLE ratings
    ADD CONSTRAINT uk_ratings_user_restaurant UNIQUE (user_id, restaurant_id);
