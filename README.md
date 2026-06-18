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

```bash
gradle test
gradle bootRun
```

로컬 DB 환경 변수는 `.env.example`을 참고하세요.

## 문서

- [개요](docs/개요.md)
- [개발 계획](docs/개발-계획.md)

