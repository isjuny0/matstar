# GitHub Actions Docker CI/CD

## 배포 흐름

1. Pull Request와 작업 브랜치 push에서 `./gradlew test`를 실행한다.
2. `main` push에서 테스트가 성공하면 Docker 이미지를 GHCR에 발행한다.
3. 이미지는 `sha-<commit SHA>`와 `latest` 태그로 발행한다.
4. `production` 환경의 배포 작업이 GitHub OIDC로 AWS 임시 자격 증명을 발급받는다.
5. SSM Run Command가 EC2에 배포 명령을 전송하고, EC2는 커밋 SHA 이미지를 pull한다.
6. EC2는 `docker compose up -d --no-build`로 앱을 교체하고 `http://127.0.0.1:8080/api/health`를 확인한다.
7. GitHub Actions는 SSM 명령 상태와 표준 출력·오류를 조회해 배포 성공 여부를 판정한다.
8. health check 성공 후 최신 SHA 이미지 3개만 남기고, 더 오래된 SHA 태그를 제거한다.

같은 브랜치에 새 push가 들어오면 이전 워크플로는 취소한다. 배포 직전에도 EC2의 `origin/main`이 배포 대상 SHA와 같은지 확인해, 이전 워크플로가 최신 배포를 덮어쓰지 않도록 한다.

`deploy/web`과 Nginx 설정은 Docker 컨테이너와 별개로 제공하므로, 정적 웹 변경은 [README.md](README.md)의 수동 배포 절차를 사용한다.

SSM 배포는 EC2에 인바운드 SSH 22번 포트를 열거나 PEM 키를 GitHub에 저장하지 않는다. 동시에 실행된 배포 명령은 EC2의 `/var/lock/matstar-deploy.lock`으로 직렬화한다.

## AWS 설정

### EC2 인스턴스 역할

EC2에 `AmazonSSMManagedInstanceCore` 정책을 가진 인스턴스 프로파일을 연결한다. Systems Manager에서 인스턴스가 `Online`이어야 한다.

### GitHub OIDC 공급자

IAM에 다음 OpenID Connect 공급자를 추가한다.

| 항목 | 값 |
| --- | --- |
| 공급자 URL | `https://token.actions.githubusercontent.com` |
| Audience | `sts.amazonaws.com` |

### GitHub 배포 역할

GitHub Actions가 인수할 IAM 역할의 신뢰 정책은 `isjuny0/matstar`의 `production` Environment로 제한한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": {
        "Federated": "arn:aws:iam::422932391372:oidc-provider/token.actions.githubusercontent.com"
      },
      "Action": "sts:AssumeRoleWithWebIdentity",
      "Condition": {
        "StringEquals": {
          "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
          "token.actions.githubusercontent.com:sub": "repo:isjuny0/matstar:environment:production"
        }
      }
    }
  ]
}
```

배포 역할은 `AWS-RunShellScript`를 현재 EC2 인스턴스에 전송하고 결과를 조회할 수 있어야 한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ssm:SendCommand",
      "Resource": [
        "arn:aws:ssm:ap-northeast-2::document/AWS-RunShellScript",
        "arn:aws:ec2:ap-northeast-2:422932391372:instance/i-066630604dbc34516"
      ]
    },
    {
      "Effect": "Allow",
      "Action": [
        "ssm:GetCommandInvocation",
        "ssm:ListCommandInvocations"
      ],
      "Resource": "*"
    }
  ]
}
```

## GitHub 설정

GitHub 저장소의 `Settings > Environments`에서 `production` 환경을 생성한다. 배포 설정은 이 환경의 Variables에 등록한다.

### Environment Variables

| Variable | 예시 |
| --- | --- | --- |
| `AWS_DEPLOY_ROLE_ARN` | `arn:aws:iam::422932391372:role/MatstarGitHubDeployRole` |
| `AWS_REGION` | `ap-northeast-2` |
| `EC2_INSTANCE_ID` | `i-066630604dbc34516` |
| `EC2_DEPLOY_PATH` | `/home/ubuntu/matstar` |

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

비공개 패키지를 유지하려면 GitHub에서 `read:packages`만 가진 토큰을 생성한다. Session Manager로 EC2에 접속해 root Docker 인증을 한 번 설정한다.

```bash
read -s GHCR_TOKEN
echo "$GHCR_TOKEN" | sudo docker login ghcr.io --username isjuny0 --password-stdin
unset GHCR_TOKEN
```

토큰은 SSM 명령 문자열이나 GitHub Actions 로그에 포함하지 않는다. 토큰을 폐기하거나 만료 정책이 변경되면 EC2에서 Docker 로그인만 다시 실행한다.

## 최초 전환

이 워크플로가 main에서 처음 실행되기 전에 EC2가 Session Manager에 연결되고, GHCR root Docker 인증이 설정되어 있어야 한다. EC2의 저장소는 `origin/main`을 읽을 수 있어야 한다.

```bash
cd ~/matstar
git pull --ff-only origin main
```

이후 main에 머지되는 변경부터 GitHub Actions가 GHCR 이미지를 pull해 자동 배포한다.

SSM 배포가 한 번 성공한 후 EC2 보안 그룹에서 SSH 22번 인바운드 규칙을 제거한다.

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
