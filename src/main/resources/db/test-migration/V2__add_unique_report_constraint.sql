ALTER TABLE reports
    ADD CONSTRAINT uk_reports_reporter_target UNIQUE (reporter_id, target_type, target_id);
