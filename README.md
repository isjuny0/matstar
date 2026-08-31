<div align="center">
  <img src="docs/assets/app-icon.png" alt="Matstar App Icon" width="180" />

  <h1>맛스타 백엔드</h1>
  <p><strong>진짜 맛집은 친구가 안다.</strong></p>
  <p>지인 평점 기반 지도와 3초 평점 등록 경험을 제공하는 맛집 서비스의 Spring Boot 백엔드입니다.</p>
</div>

---

## 한눈에 보기

맛스타는 리뷰 이벤트와 체험단에 흔들리지 않는 맛집 평점 경험을 목표로 합니다.

- **편의성**: 식당을 나온 직후, 3초 안에 평점을 남길 수 있도록 설계했습니다.
- **평점 지도**: 평균 점수와 친구 평점을 지도 위에서 바로 확인합니다.
- **지인 연결**: 초대 링크로만 친구를 연결해 관계 기반 노출을 단순하게 유지합니다.
- **안전한 운영**: 신고, 차단, 계정 정지, 계정 탈퇴까지 포함한 기본 운영 흐름을 제공합니다.

## 현재 제공하는 기능

### 인증
- 카카오 로그인
- Sign in with Apple
- 자체 JWT access token / refresh token 발급
- 계정 정지 시 로그인 및 토큰 사용 차단

### 식당
- 현재 위치 기반 주변 식당 조회
- 식당 키워드 검색
- 카카오 로컬 API 기반 선택 식당 저장 및 갱신
- 가고 싶은 식당 저장 / 해제 및 최신순 목록 조회

### 평점
- 별점 1~5점, 0.5점 단위 등록
- 선택형 한 줄 리뷰
- 본인 평점 수정 및 삭제
- 내 평점 목록 조회
- 식당별 내 평점 + 친구 평점 조회
- 내 평점과 친구 평점을 함께 보는 통합 피드

### 지도
- 지도 영역 내 평점 핀 조회
- 평균 점수 기반 핀 색상 구분
- 카테고리 필터
- `regionKey` 기반 클러스터링용 응답 제공
- 지도 검색바용 주소 검색

### 친구 / 보안
- 초대 링크 생성 및 수락
- 초대 링크 철회
- 친구 관계 해제
- 사용자 차단 / 차단 해제
- 사용자 및 평점 신고
- 계정 탈퇴 및 관련 데이터 삭제
- Thymeleaf 기반 관리자 신고 운영 화면

## 핵심 설계

| 항목 | 결정 |
| --- | --- |
| 친구 연결 | 초대 링크 수락 시 양방향 관계 생성 |
| 평점 공개 | 연결된 친구에게만 공개 |
| 평점 저장 | 별점 선택 후 저장 버튼으로 완료 |
| 평가 수정 / 삭제 | 본인만 가능, 시간 제한 없음 |
| 지도 필터 | 카테고리 |
| 지도 핀 | 평균 점수 표시 + `regionKey` 기반 클러스터링 |
| 위치 검색 | 주소 검색 중심 |
| 운영 방식 | 1인 개발 기준의 모듈형 모놀리스 |

## 주요 API

| 영역 | 대표 경로 |
| --- | --- |
| 인증 | `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout` |
| 내 계정 | `DELETE /api/me` |
| 식당 | `GET /api/restaurants/nearby`, `GET /api/restaurants/search`, `GET /api/locations/search`, `PUT /api/restaurant-saves/:restaurantId` |
| 평점 | `POST /api/ratings`, `PATCH /api/ratings/:id`, `DELETE /api/ratings/:id`, `GET /api/ratings/me` |
| 식당별 평점 | `GET /api/ratings/restaurants/:restaurantId` |
| 지도 평점 | `GET /api/map/ratings` |
| 친구 | `GET /api/feed`, `GET /api/feed/friends`, `POST /api/invites`, `GET /api/invites/current`, `POST /api/invites/:token/accept`, `DELETE /api/follows/:userId` |
| 차단 | `POST /api/blocks/:userId`, `DELETE /api/blocks/:userId`, `GET /api/blocks` |
| 신고 | `POST /api/reports` |
| 운영자 | `/admin` 신고 운영 화면, 사용자 정지·해제, 신고 대상 평점 삭제, 리뷰 금칙어 목록·등록·수정 |

## 기술 스택

| 영역 | 선택 |
| --- | --- |
| 백엔드 | Spring Boot, Java 17 |
| DB | PostgreSQL, PostGIS |
| 인증 | Kakao Login, Sign in with Apple, JWT |
| 메일 | Spring Mail |
| 테스트 | JUnit 5, Spring Boot Test |
| 배포 단위 | 모듈형 모놀리스 |

## 문서

- [API 계약](docs/API-계약.md)
- [데이터 모델](docs/데이터-모델.md)
- [개발 계획](docs/개발-계획서.md)

## 개발 원칙

- 1인 개발 기준으로 범위를 단순하게 유지합니다.
- YAGNI를 지키고, 필요한 기능만 구현합니다.
- 문서와 실제 계약이 어긋나지 않도록 우선 정리합니다.
- 기능은 작게 쪼개서 커밋하고, 검증 가능한 단위로 진행합니다.

## 현재 상태

- [x] 서비스/도메인 기본 설계
- [x] 인증 및 토큰 기반 세션
- [x] 식당 조회 및 저장
- [x] 평점 등록 / 조회 / 지도 노출
- [x] 친구 / 차단 / 신고 / 탈퇴 흐름
- [x] 관리자 신고 운영 화면
- [x] 테스트 정리 및 CI 통과 기준 정비
- [x] Sign in with Apple 인증, 신규 가입 이름 보완, 탈퇴 시 Apple 인증 철회
- [ ] iOS 클라이언트와의 최종 계약 동기화
- [ ] 베타 운영용 점검 항목 정리

---

*맛스타 · iOS 우선 · 친구 평점 기반 맛집 지도*
