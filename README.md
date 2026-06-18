# 맛스타

진짜 맛집은 친구가 안다.

맛스타는 실제 방문자의 별점을 지인 네트워크 기반 지도에서 확인하는 맛집 평점 앱입니다. 첫 출시는 iOS 우선이며, 백엔드는 Spring Boot 기반 모듈형 모놀리스로 시작합니다.

## 핵심 방향

- 편의성: 앱 실행 후 주변 식당 선택, 별점 선택, 저장 3탭으로 평점 등록
- 지인 네트워킹: 모르는 사람의 리뷰보다 친구의 평점을 지도에서 빠르게 확인
- 1인 개발: P0 범위 외 기능을 동결하고 TestFlight 제한 베타부터 검증

## 기술 스택

- Backend: Spring Boot, Java 17, Spring Security, Spring Data JPA
- Database: PostgreSQL, PostGIS, Flyway
- Mobile: React Native, iOS 우선
- Auth: Kakao Login, Sign in with Apple, 자체 JWT

## 브랜치 컨벤션

브랜치는 아래 형식을 사용합니다.

```text
feat/기능명#이슈번호
fix/기능명#이슈번호
refactor/기능명#이슈번호
docs/문서명#이슈번호
```

예시:

```bash
git switch -c 'feat/apple-login#12'
```

`#`가 포함되므로 셸에서 브랜치명을 따옴표로 감싸는 것을 권장합니다.

## 실행

### 1. 환경 변수 준비

`.env` 파일이 저장소 루트에 있으니 필요하면 값만 수정합니다.

### 2. 로컬 DB 실행

```bash
docker compose up -d postgres
```

PostgreSQL 16 + PostGIS 컨테이너가 실행됩니다. 기본 호스트 포트는 기존 로컬 PostgreSQL과 충돌하지 않도록 `15432`를 사용합니다.

### 3. 테스트

```bash
set -a
source .env
set +a
gradle test
```

테스트는 `test` 프로필과 H2 전용 Flyway 마이그레이션을 사용합니다. 실행 전에 `.env`를 로드해야 합니다.

### 4. 서버 실행

```bash
set -a
source .env
set +a
gradle bootRun
```

상태 확인:

```bash
curl http://localhost:8080/api/health
```

## 프로필

- `local`: Docker Compose PostgreSQL/PostGIS 사용
- `test`: H2 인메모리 DB 사용
- `prod`: 환경 변수 기반 외부 DB 사용

## CI

GitHub Actions에서 push와 pull request 시 `gradle test`를 실행합니다.

## 문서

- [개요](docs/개요.md)
- [개발 계획](docs/개발-계획.md)
