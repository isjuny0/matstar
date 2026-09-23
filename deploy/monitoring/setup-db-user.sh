#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

# Compose reads the EC2 .env file; keep the password out of shell history and logs.
monitoring_password="$(bash deploy/monitoring/compose.sh config --format json \
    | python3 -c 'import json, sys; print(json.load(sys.stdin)["services"]["postgres-exporter"]["environment"]["DATA_SOURCE_PASS"])')"

docker compose -f docker-compose.prod.yml exec -T \
    -e "MONITORING_DB_PASSWORD=$monitoring_password" postgres \
    sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -v monitor_password="$MONITORING_DB_PASSWORD"' <<'SQL'
SELECT 'CREATE ROLE matstar_monitor LOGIN'
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'matstar_monitor')
\gexec

ALTER ROLE matstar_monitor PASSWORD :'monitor_password';
GRANT pg_monitor TO matstar_monitor;
SELECT format('GRANT CONNECT ON DATABASE %I TO matstar_monitor', current_database())
\gexec
SQL
