ALTER TABLE admin_sessions
    ADD COLUMN csrf_token_hash VARCHAR(64) NOT NULL;
