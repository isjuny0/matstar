create table apple_refresh_tokens (
    profile_id bigint primary key references profiles (id),
    encrypted_refresh_token text not null,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);
