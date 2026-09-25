# 맛스타 데이터 모델

> 기준: 현재 엔티티와 마이그레이션, 서비스 계약

## 1. 기본 원칙

- 식당과 사용자 정보는 DB를 단일 기준으로 본다.
- 친구 관계, 차단, 신고, 멱등성 기록은 모두 서버가 최종 판정한다.
- 삭제는 기본적으로 물리 삭제를 사용한다.
- 화면 노출 여부는 단순 저장값이 아니라 관계/상태를 함께 보고 결정한다.

## 2. `profiles`

사용자 프로필 테이블.

### 주요 컬럼

- `id`
- `nickname`
- `avatar_url`
- `status`
- `created_at`
- `updated_at`

### 제약

- `nickname`은 중복을 허용한다.
- `status`는 `ACTIVE`, `SUSPENDED`만 사용한다.

### 용도

- 인증 사용자와 1:1로 연결된다.
- 지도, 평점, 친구, 차단, 신고의 기준 프로필이다.
- `SUSPENDED` 사용자는 타 사용자 조회에서 제외된다.

## 3. `auth_identities`

외부 로그인 식별자 테이블.

### 주요 컬럼

- `id`
- `profile_id`
- `provider`
- `provider_subject`
- `created_at`
- `updated_at`

### 제약

- `(provider, provider_subject)`는 유일해야 한다.
- `(profile_id, provider)`는 유일해야 한다.

### 용도

- 카카오 또는 Apple 외부 식별자를 내부 프로필에 매핑한다.
- 로그인 시 기존 계정을 재사용할 때 기준이 된다.

## 4. `refresh_tokens`

refresh token 보관 테이블.

### 주요 컬럼

- `id`
- `profile_id`
- `provider`
- `token_hash`
- `expires_at`
- `revoked_at`
- `created_at`

### 제약

- `token_hash`는 유일해야 한다.
- `profile_id`는 사용자 삭제 시 함께 정리된다.

### 용도

- 로그인과 갱신 세션을 서버에서 관리한다.
- 로그아웃, 재발급, 계정 정지, 탈퇴 시 무효화한다.

## 4.1 `apple_refresh_tokens`

Apple 인증 철회용 refresh token 보관 테이블.

### 주요 컬럼

- `profile_id`
- `encrypted_refresh_token`
- `created_at`
- `updated_at`

### 제약

- `profile_id`는 기본 키이며 `profiles.id`를 참조한다.
- refresh token 원문은 저장하지 않고 AES-GCM으로 암호화한 값만 저장한다.

### 용도

- Apple authorization code 교환으로 받은 refresh token을 보관한다.
- 계정 탈퇴 후 Apple `/auth/revoke` 호출에 사용하고, 내부 계정 삭제와 함께 제거한다.

## 4.2 `apple_revocation_tasks`

Apple 인증 연결 철회를 재시도하기 위한 작업 테이블.

### 주요 컬럼

- `id`
- `encrypted_refresh_token`
- `status`
- `attempt_count`
- `next_attempt_at`
- `processing_until`
- `last_error`
- `created_at`
- `updated_at`

### 제약과 처리

- 탈퇴한 프로필도 철회 작업을 계속 처리할 수 있도록 `profile_id` 외래 키를 두지 않는다.
- Apple refresh token 원문 대신 암호문만 저장한다.
- 탈퇴 트랜잭션에서 작업을 저장하고, 커밋 뒤 철회를 시도한다.
- 성공한 작업은 삭제한다. 네트워크 장애와 Apple 서버 오류만 5분, 30분 간격으로 두 번 재시도한다.
- 복호화 불가, 영구 거절, 세 번째 시도 실패 시 작업과 암호화된 토큰을 즉시 삭제한다. 기존 `FAILED` 작업도 V27 마이그레이션에서 삭제한다.

## 5. `restaurants`

식당 테이블.

### 주요 컬럼

- `id`
- `provider`
- `provider_place_id`
- `name`
- `category`
- `category_key`
- `address`
- `cadastral_address`
- `latitude`
- `longitude`
- `created_at`
- `updated_at`

### 제약

- `(provider, provider_place_id)`는 유일해야 한다.
- `provider`는 카카오 기준 장소 공급자 식별자다.

### 용도

- 카카오 로컬 API 결과를 저장한다.
- 지도, 식당 상세, 평점 목록의 기준 엔티티다.

### 저장 규칙

- `category`는 화면 표시용 문자열이다.
- `category_key`는 표준 카테고리 필터용 값이다.
- `address`는 도로명 주소 또는 기본 주소다.
- `cadastral_address`는 지번 주소다.
- `latitude`, `longitude`는 지도 표시 좌표다.

## 6. `restaurant_saves`

가고 싶은 식당 저장 테이블.

### 주요 컬럼

- `id`
- `profile_id`
- `restaurant_id`
- `created_at`

### 제약

- `(profile_id, restaurant_id)`는 유일해야 한다.
- 프로필 삭제 시 해당 저장 기록도 함께 삭제한다.

### 용도

- 평점과 독립적으로 사용자가 나중에 방문할 식당을 저장한다.
- 저장 목록은 `id` 내림차순으로 커서 조회한다.

## 7. `ratings`

평점 테이블.

### 주요 컬럼

- `id`
- `user_id`
- `restaurant_id`
- `score`
- `review`
- `visited_at`
- `created_at`
- `updated_at`

### 제약

- `(user_id, restaurant_id)`는 유일해야 한다.
- `score`는 `1.0 ~ 5.0` 범위여야 한다.
- `score`는 0.5 단위만 허용한다.
- `review`는 Unicode 공백을 포함한 공백 정규화 후 최대 100자다. 빈 리뷰는 `null`로 저장한다.
- `review`는 설정된 금칙어를 포함할 수 없다.
- 내 평점 목록 조회를 위해 `(user_id, visited_at DESC, id DESC)` 인덱스를 사용한다.

### 용도

- 사용자당 식당별 현재 평점 1개를 저장한다.
- 평점 수정 시 기존 행을 갱신한다.
- 내 평점, 친구 평점, 지도 평점의 원본 데이터다.
- 내 평점 목록은 `visited_at`, `id` 복합 커서로 최신순 조회한다.

### 삭제

- 평점 삭제는 물리 삭제다.

## 8. `follows`

친구 관계 테이블.

### 주요 컬럼

- `follower_id`
- `following_id`
- `created_at`

### 제약

- `(follower_id, following_id)`는 유일해야 한다.
- 자기 자신 관계는 허용하지 않는다.

### 용도

- 초대 링크 수락 시 양방향 레코드 2개를 만든다.
- 친구 여부는 레코드 존재로 판단한다.
- 도메인 계약상 별도 상태값은 사용하지 않는다.

### 읽기 규칙

- 친구 목록은 `created_at` 기준으로 정렬한다.
- 정지된 프로필은 결과에서 제외한다.

## 9. `invite_links`

초대 링크 테이블.

### 주요 컬럼

- `id`
- `inviter_id`
- `token`
- `expires_at`
- `revoked_at`
- `use_count`
- `max_uses`
- `created_at`

### 제약

- `token`은 유일해야 한다.
- 사용자당 활성 링크는 하나만 유지한다.
- 기본 만료는 72시간이다.
- 기본 최대 사용 수는 10이다.

### 용도

- 친구 연결의 기본 진입점이다.
- 이미 연결된 사용자는 멱등 성공으로 처리한다.
- 활성 링크 생성 요청은 기존 활성 링크를 반환한다.

## 10. `blocks`

차단 테이블.

### 주요 컬럼

- `blocker_id`
- `blocked_id`
- `created_at`

### 제약

- `(blocker_id, blocked_id)`는 유일해야 한다.
- 자기 자신 차단은 허용하지 않는다.

### 용도

- 차단은 방향성이 있다.
- 서비스 계층에서 양방향 노출 차단으로 판정한다.
- 차단된 사용자끼리는 재연결할 수 없다.

## 11. `reports`

신고 테이블.

### 주요 컬럼

- `id`
- `reporter_id`
- `target_type`
- `target_id`
- `reason`
- `status`
- `target_snapshot`
- `created_at`
- `resolved_at`
- `resolved_by_admin_id`
- `resolution_note`

### 제약

- `(reporter_id, target_type, target_id)`는 유일해야 한다.
- `target_type`은 `USER`, `RATING`만 사용한다.
- `status`는 `PENDING`, `RESOLVED`, `DISMISSED`를 사용한다.

### 용도

- 사용자 또는 평점을 신고한다.
- 계정이 유지되는 동안 검토에 필요한 대상 정보를 `target_snapshot`으로 저장한다.
- 계정 탈퇴 시 신고자가 작성한 신고, 탈퇴 사용자를 대상으로 한 신고, 탈퇴 사용자의 평점을 대상으로 한 신고를 모두 삭제한다.

## 12. `idempotency_records`

평점 생성 멱등성 테이블.

### 주요 컬럼

- `user_id`
- `idempotency_key`
- `request_hash`
- `response_body`
- `expires_at`
- `created_at`

### 제약

- `(user_id, idempotency_key)`는 유일해야 한다.
- TTL은 24시간이다.

### 용도

- 평점 생성의 중복 요청을 막는다.
- 같은 요청 재시도에는 같은 응답 본문을 돌려준다.

## 13. `analytics_events`

분석 이벤트 테이블.

### 주요 컬럼

- `id`
- `user_id`
- `name`
- `properties`
- `created_at`

### 용도

- 온보딩, 평점 등록, 지도 열기, 신고 등의 퍼널을 기록할 수 있도록 준비된 테이블이다.
- 원문 리뷰, 정확한 위치, 토큰은 저장하지 않는다.
- 현재 서버의 분석 이벤트 수집은 구현되어 있지 않다.

## 14. `prohibited_words`

평점 리뷰 금칙어 테이블.

### 주요 컬럼

- `id`
- `word`
- `normalized_word`
- `active`
- `created_at`
- `updated_at`

### 제약

- `normalized_word`는 유일해야 한다.
- `word`와 `normalized_word`는 최대 100자다.
- `normalized_word`는 Unicode 공백과 대소문자를 정규화한 비교용 값이다.

### 용도

- 활성 금칙어만 평점 생성·수정 리뷰 검사에 사용한다.
- 삭제 대신 `active = false`로 비활성화한다.
- 초기 금칙어는 Flyway 마이그레이션으로 등록하고 이후 운영자 API로 관리한다.

## 15. `admin_users`

운영자 계정 테이블.

### 주요 컬럼

- `id`
- `email`
- `password_hash`
- `created_at`
- `last_login_at`

### 제약

- `email`은 유일해야 한다.

### 용도

- 운영자 로그인과 신고 처리 이력을 위한 계정을 관리한다.

## 16. `admin_sessions`

운영자 세션 테이블.

### 주요 컬럼

- `id`
- `admin_user_id`
- `token_hash`
- `csrf_token_hash`
- `expires_at`
- `created_at`
- `revoked_at`

### 제약

- `token_hash`는 유일해야 한다.

### 용도

- 운영자 세션과 CSRF 토큰을 서버에서 검증한다.
- 만료 또는 폐기된 세션은 사용할 수 없다.

## 17. 관계 요약

- `auth_identities.profile_id -> profiles.id`
- `refresh_tokens.profile_id -> profiles.id`
- `apple_refresh_tokens.profile_id -> profiles.id`
- `apple_revocation_tasks`는 삭제된 프로필과 연결하지 않는 독립 작업 테이블
- `restaurants`는 독립 저장소
- `restaurant_saves.profile_id -> profiles.id`
- `restaurant_saves.restaurant_id -> restaurants.id`
- `ratings.user_id -> profiles.id`
- `ratings.restaurant_id -> restaurants.id`
- `follows`는 `profiles` 간 자기 참조
- `invite_links.inviter_id -> profiles.id`
- `blocks`는 `profiles` 간 자기 참조
- `reports.reporter_id -> profiles.id`
- `reports.resolved_by_admin_id -> admin_users.id`
- `idempotency_records.user_id`는 `profiles.id`와 같은 사용자 기준 키다
- `admin_sessions.admin_user_id -> admin_users.id`
