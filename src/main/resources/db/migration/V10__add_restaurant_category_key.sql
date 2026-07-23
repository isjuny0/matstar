ALTER TABLE restaurants
    ADD COLUMN category_key VARCHAR(30);

CREATE INDEX idx_restaurants_category_key ON restaurants (category_key);
