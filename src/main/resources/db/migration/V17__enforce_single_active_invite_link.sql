WITH ranked_active_links AS (
    SELECT
        id,
        ROW_NUMBER() OVER (
            PARTITION BY inviter_id
            ORDER BY created_at DESC, id DESC
        ) AS row_number
    FROM invite_links
    WHERE revoked_at IS NULL
      AND expires_at > now()
      AND use_count < max_uses
)
UPDATE invite_links invite_link
SET revoked_at = now()
FROM ranked_active_links ranked
WHERE invite_link.id = ranked.id
  AND ranked.row_number > 1;
