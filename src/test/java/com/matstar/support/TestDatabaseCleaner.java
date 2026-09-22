package com.matstar.support;

import org.springframework.jdbc.core.JdbcTemplate;

public final class TestDatabaseCleaner {

    private TestDatabaseCleaner() {
    }

    public static void clean(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("delete from blocks");
        jdbcTemplate.execute("delete from reports");
        jdbcTemplate.execute("delete from ratings");
        jdbcTemplate.execute("delete from restaurant_saves");
        jdbcTemplate.execute("delete from follows");
        jdbcTemplate.execute("delete from invite_links");
        jdbcTemplate.execute("delete from refresh_tokens");
        jdbcTemplate.execute("delete from apple_revocation_tasks");
        jdbcTemplate.execute("delete from apple_refresh_tokens");
        jdbcTemplate.execute("delete from idempotency_records");
        jdbcTemplate.execute("delete from auth_identities");
        jdbcTemplate.execute("delete from analytics_events");
        jdbcTemplate.execute("delete from restaurants");
        jdbcTemplate.execute("delete from profiles");
    }
}
