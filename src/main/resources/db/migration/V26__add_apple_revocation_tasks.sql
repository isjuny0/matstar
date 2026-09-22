create table apple_revocation_tasks (
    id bigserial primary key,
    encrypted_refresh_token text not null,
    status varchar(20) not null,
    attempt_count integer not null,
    next_attempt_at timestamp with time zone not null,
    processing_until timestamp with time zone,
    last_error varchar(100),
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);

create index idx_apple_revocation_tasks_ready
    on apple_revocation_tasks (status, next_attempt_at);
