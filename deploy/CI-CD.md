# GitHub Actions Docker CI/CD

## 배포 흐름

1. Pull Request와 작업 브랜치 push에서 `./gradlew test`를 실행한다.
2. `main` push에서 테스트가 성공하면 Docker 이미지를 GHCR에 발행한다.
3. 이미지는 `sha-<commit SHA>`와 `latest` 태그로 발행한다.
4. `production` 환경의 배포 작업이 EC2에 SSH로 접속한다.
5. EC2는 커밋 SHA 이미지를 pull하고 `docker compose up -d --no-build`로 앱을 교체한다.
6. `http://127.0.0.1:8080/api/health`가 성공해야 배포를 성공으로 처리한다.
7. health check 성공 후 최신 SHA 이미지 3개만 남기고, 더 오래된 SHA 태그를 제거한다.

같은 브랜치에 새 push가 들어오면 이전 워크플로는 취소한다. 배포 직전에도 EC2의 `origin/main`이 배포 대상 SHA와 같은지 확인해, 이전 워크플로가 최신 배포를 덮어쓰지 않도록 한다.

`deploy/web`과 Nginx 설정은 Docker 컨테이너와 별개로 제공하므로, 정적 웹 변경은 [README.md](README.md)의 수동 배포 절차를 사용한다.

## GitHub 설정

GitHub 저장소의 `Settings > Environments`에서 `production` 환경을 생성한다. 배포 Secrets는 이 환경에 등록한다.

### GitHub Secrets에만 등록할 값

| Secret | 값 | 이유 |
| --- | --- | --- |
| `EC2_SSH_PRIVATE_KEY` | EC2 접속용 PEM 파일 전체 내용 | EC2 원격 배포 인증 |
| `EC2_SSH_FINGERPRINT` | EC2 SSH ED25519 SHA256 fingerprint | SSH 서버 위조 방지 |
| `GHCR_READ_TOKEN` | `read:packages` 권한만 있는 GitHub token | 비공개 GHCR 이미지 pull |

### GitHub Secrets에 등록하는 배포 설정

| Secret | 예시 |
| --- | --- |
| `EC2_HOST` | EC2 Elastic IP 또는 배포 도메인 |
| `EC2_USER` | `ubuntu` |
| `EC2_DEPLOY_PATH` | `/home/ubuntu/matstar` |
| `GHCR_USERNAME` | `isjuny0` |

`GITHUB_TOKEN`은 GitHub Actions가 자동으로 제공하므로 별도로 만들거나 등록하지 않는다. 이미지를 발행하는 `publish` 작업에만 `packages: write` 권한을 부여한다.

### EC2 `.env`에만 유지할 값

아래 값은 앱과 DB가 EC2에서만 사용한다. GitHub Actions에는 전달하지 않으며, GitHub Secrets에도 중복 저장하지 않는다.

```ini
POSTGRES_PASSWORD=
DB_PASSWORD=
AUTH_JWT_SECRET=
KAKAO_LOCAL_REST_API_KEY=
APPLE_PRIVATE_KEY=
APPLE_TOKEN_ENCRYPTION_KEY=
SPRING_MAIL_PASSWORD=
ADMIN_BOOTSTRAP_PASSWORD=
```

`.env`는 저장소에 커밋하지 않는다. 배포 작업은 이 파일을 덮어쓰지 않는다.

## 사전 준비

### 1. EC2 Git 접근

EC2의 `~/matstar`는 `origin/main`을 읽을 수 있어야 한다. 배포 중 Compose 파일도 최신 main으로 갱신한다.

```bash
cd ~/matstar
git fetch origin main
git pull --ff-only origin main
```

### 2. GHCR 읽기 토큰

비공개 패키지를 유지하려면 GitHub에서 `read:packages`만 가진 토큰을 생성해 `GHCR_READ_TOKEN`에 등록한다.

### 3. SSH fingerprint 확인

로컬에서 아래 명령으로 fingerprint를 확인한 뒤, 출력의 `SHA256:...` 값을 `EC2_SSH_FINGERPRINT`에 등록한다.

```bash
ssh-keyscan -t ed25519 <EC2_HOST> 2>/dev/null | ssh-keygen -lf - -E sha256
```

## 최초 전환

이 워크플로가 main에서 처음 실행되기 전에는 EC2의 Compose 파일이 새 이미지 방식을 알아야 한다. PR을 merge한 뒤 EC2에서 한 번만 최신 main을 반영한다.

```bash
cd ~/matstar
git pull --ff-only origin main
```

이후 main에 머지되는 변경부터 GitHub Actions가 GHCR 이미지를 pull해 자동 배포한다.

## 확인

GitHub의 `Actions`에서 다음 순서를 확인한다.

1. `test` 성공
2. `publish` 성공 및 GHCR 이미지 생성
3. `deploy` 성공

EC2에서도 현재 실행 이미지를 확인할 수 있다.

```bash
docker inspect matstar-app --format '{{.Config.Image}}'
curl -fsS http://127.0.0.1:8080/api/health
```

## 이미지 보존 정책

- 현재 배포 이미지와 직전 2개 SHA 이미지를 보존한다.
- 3개를 초과하는 SHA 태그는 배포 성공 후 제거한다.
- 사용 중인 이미지 삭제가 거부되면 배포는 실패하지 않고 해당 이미지를 유지한다.
- `latest`는 편의 태그이며, 롤백 기준은 항상 `sha-<commit SHA>`다.

## 수동 롤백

이전 성공 배포의 SHA 이미지를 지정해 앱만 다시 실행한다.

```bash
cd ~/matstar
APP_IMAGE=ghcr.io/isjuny0/matstar:sha-<previous-commit-sha> \
docker compose -f docker-compose.prod.yml up -d --no-build
```

Flyway 마이그레이션은 되돌리지 않는다. 이전 이미지가 현재 DB 스키마와 호환되는지 확인한 뒤 롤백한다.
