#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
monitoring_env="$repo_root/deploy/monitoring/.env"

if [[ ! -f "$monitoring_env" ]]; then
    echo "Create deploy/monitoring/.env with MONITORING_DB_PASSWORD and GRAFANA_ADMIN_PASSWORD first." >&2
    exit 1
fi

cd "$repo_root"
exec docker compose \
    --env-file "$repo_root/.env" \
    --env-file "$monitoring_env" \
    -f "$repo_root/docker-compose.monitoring.yml" "$@"
