#!/usr/bin/env bash

set -euo pipefail

: "${APP_IMAGE:?APP_IMAGE is required}"
: "${DEPLOY_SHA:?DEPLOY_SHA is required}"
: "${DEPLOY_PATH:?DEPLOY_PATH is required}"

cd "$DEPLOY_PATH"

if [[ "$(sudo -u ubuntu -H git -C "$DEPLOY_PATH" rev-parse HEAD)" != "$DEPLOY_SHA" ]]; then
    echo "main이 갱신되어 배포를 건너뜁니다."
    exit 0
fi

APP_IMAGE="$APP_IMAGE" docker compose -f docker-compose.prod.yml pull app
APP_IMAGE="$APP_IMAGE" docker compose -f docker-compose.prod.yml up -d --no-build --remove-orphans

for attempt in $(seq 1 18); do
    if curl -fsS http://127.0.0.1:8080/api/health >/dev/null; then
        KEEP_SHA_IMAGES=3
        APP_IMAGE_REPOSITORY="${APP_IMAGE%:*}"
        mapfile -t SHA_IMAGES < <(
            docker image ls "$APP_IMAGE_REPOSITORY" --format '{{.Repository}}:{{.Tag}}' \
                | awk '/:sha-/'
        )
        for image in "${SHA_IMAGES[@]:$KEEP_SHA_IMAGES}"; do
            docker image rm "$image" || true
        done
        docker image prune -f
        exit 0
    fi
    sleep 5
done

docker compose -f docker-compose.prod.yml logs --tail=100 app
exit 1
