ALTER TABLE reports
    ADD COLUMN resolved_by_admin_id BIGINT REFERENCES admin_users(id),
    ADD COLUMN resolution_note VARCHAR(500);
