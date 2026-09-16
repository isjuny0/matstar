# 맛스타 API 계약

> 기준: 현재 백엔드 컨트롤러와 DTO, iOS 화면별 계약

## 1. 공통 규칙

- 모든 API는 `ResponseDto`로 응답한다.
- 인증이 필요한 API는 `Authorization: Bearer <accessToken>`을 사용한다.
- 잘못된 입력은 `400 Bad Request`다.
- 인증 실패는 `401 Unauthorized`다.
- 권한 없는 접근은 `403 Forbidden`이다.
- 존재하지 않는 리소스는 `404 Not Found`다.
- 중복 요청과 충돌은 `409 Conflict`다.
- 만료/철회/사용 초과 초대 링크는 `410 Gone`이다.
- `Positive` 값은 1 이상의 정수만 허용한다.
- `nearby`와 `search`의 `limit` 상한은 15다.
- `nearby`의 `radiusMeters` 상한은 200이다.
- `map/ratings`의 `limit`은 기본 30, 상한 50이다.

## 2. 인증

### `POST /api/auth/login`

로그인 요청 본문:

- `provider`: `KAKAO` 또는 `APPLE`
- `externalToken`: 카카오 access token 또는 Apple identity token
- `appleDisplayName`: Apple 최초 로그인에서만 선택적으로 전달하는 표시명, 최대 30자
- `appleAuthorizationCode`: iOS의 Apple authorization code. Apple refresh token 발급과 탈퇴 시 인증 철회에 사용한다.

- 카카오 로그인은 카카오 사용자 정보의 닉네임을 그대로 사용한다.
- Apple 로그인은 Apple JWKS 서명, issuer, audience, 만료 시간을 검증하고 `sub`를 계정 식별자로 사용한다.
- Apple은 이름을 항상 제공하지 않는다. 신규 Apple 프로필에 `appleDisplayName`이 없으면 `400 APPLE_DISPLAY_NAME_REQUIRED`를 반환하며, 클라이언트는 이름 입력 후 같은 Apple 자격 증명으로 재시도한다.
- 기존 Apple 계정 재로그인에서는 `appleDisplayName`으로 닉네임을 변경하지 않는다.
- Apple refresh token이 이미 저장된 기존 계정은 일회성 authorization code를 다시 교환하지 않는다.
- Apple authorization code 교환 응답의 `id_token`을 다시 검증하고, 최초 identity token의 `sub`와 일치할 때만 refresh token을 암호화해 보관한다.

응답:

- `accessToken`
- `tokenType`
- `expiresAt`
- `createdProfile`
- `profile`: `id`, `nickname`, `avatarUrl`
- `refreshToken`

### `POST /api/auth/refresh`

요청 본문:

- `refreshToken`

응답:

- 새 `accessToken`
- 새 `refreshToken`
- `profile`

### `POST /api/auth/logout`

요청 본문:

- `refreshToken`

응답:

- 성공 응답

### `DELETE /api/me`

인증된 사용자의 계정 탈퇴를 수행한다.

- 계정, 로그인 연결 정보, 토큰, 친구 관계, 차단, 초대 링크, 평점, 저장 기록을 삭제한다.
- 탈퇴 사용자가 작성한 신고와 탈퇴 사용자 또는 해당 사용자의 평점을 대상으로 한 신고도 함께 삭제한다.
- 보관된 Apple refresh token이 있으면 내부 삭제 커밋 후 Apple 인증 철회를 시도한다. Apple 철회 또는 refresh token 복호화 실패는 내부 계정 삭제를 되돌리지 않는다.

## 3. 식당

### `GET /api/restaurants/nearby`

현재 위치 기준 주변 식당 조회.

요청 쿼리:

- `latitude`
- `longitude`
- `radiusMeters`
- `limit`

응답 아이템 `RestaurantPreviewResponse`:

- `provider`
- `providerPlaceId`
- `name`
- `category`
- `address`
- `cadastralAddress`
- `latitude`
- `longitude`
- `distanceMeters`

### `GET /api/restaurants/search`

식당 키워드 검색.

- 카카오 `FD6` 음식점 결과 중 식당명 또는 세부 카테고리에 정규화한 검색어가 포함된 결과만 반환한다.
- 일치 결과가 없으면 성공 응답과 빈 목록을 반환한다.

요청 쿼리:

- `query`
- `latitude`, `longitude`는 둘 다 있거나 둘 다 없어야 한다.
- `limit`

응답 아이템 `RestaurantPreviewResponse`

### `GET /api/locations/search`

지도 이동용 지역 검색.

요청 쿼리:

- `query`
- `latitude`
- `longitude`

응답 아이템 `LocationSearchResponse`:

- `group`: 결과 그룹 (`REGION`, `STATION`)
- `type`: 결과 유형 (`ADMINISTRATIVE_AREA`, `ADDRESS`, `SUBWAY_STATION`)
- `name`
- `subtitle`
- `latitude`
- `longitude`
- `distanceMeters`

행정구역, 도로명·지번 주소, 지하철역만 반환한다. 결과는 행정구역 완전 일치, 지하철역, 주소 순으로 최대 10건을 반환한다.

### `POST /api/restaurants/resolve`

선택한 식당만 DB에 저장한다.

요청 본문 `RestaurantResolveRequest`:

- `provider`
- `providerPlaceId`
- `name`
- `category`
- `address`
- `cadastralAddress`
- `latitude`
- `longitude`

응답 `RestaurantResponse`:

- `id`
- `provider`
- `name`
- `category`
- `address`
- `latitude`
- `longitude`
- `distanceMeters`

### `PUT /api/restaurant-saves/{restaurantId}`

가고 싶은 식당을 저장한다.

- 이미 저장한 식당이면 성공으로 응답한다.
- `restaurantId`는 `resolve`로 저장된 내부 식당 ID여야 한다.

### `DELETE /api/restaurant-saves/{restaurantId}`

가고 싶은 식당 저장을 해제한다.

- 저장 기록이 없어도 성공으로 응답한다.

### `GET /api/restaurant-saves`

인증된 사용자가 저장한 식당을 최신순으로 조회한다.

요청 쿼리:

- `cursor?`: 이전 페이지 마지막 저장 ID
- `limit?`: 기본 30, 상한 50

응답 `RestaurantSavePageResponse`:

- `items`
- `nextCursor`
- `hasNext`

응답 아이템 `RestaurantSaveResponse`:

- `restaurantId`
- `name`
- `category`
- `address`
- `latitude`
- `longitude`
- `savedAt`

## 4. 평점

### `GET /api/ratings/me`

내 평점 목록을 커서 페이지로 조회한다.

요청 쿼리:

- `cursor?`: 이전 페이지 마지막 항목의 `visitedAt`, `ratingId`를 인코딩한 값
- `size?`: 기본 20, 상한 50

정렬:

- `visitedAt DESC`
- `ratingId DESC`

응답 `MyRatingPageResponse`:

- `content`
- `nextCursor`
- `hasNext`
- `totalCount`: 커서와 무관한 전체 내 평점 수
- `averageScore`: 커서와 무관한 전체 내 평점 평균, 소수 첫째 자리

평점이 없으면 `totalCount`는 `0`, `averageScore`는 `null`이다.

응답 아이템 `MyRatingResponse`:

- `ratingId`
- `restaurantId`
- `restaurantName`
- `restaurantCategory`
- `score`
- `review`
- `visitedAt`

### `GET /api/ratings/restaurants/{restaurantId}`

식당별 평점 조회.

- 내 평점은 1개, 친구 평점은 여러 개로 분리해 돌려준다.
- 차단 또는 정지된 사용자의 평점은 제외한다.

응답 `RestaurantRatingsResponse`:

- `restaurantId`
- `restaurantName`
- `restaurantCategory`
- `latitude`
- `longitude`
- `myRating`
- `friendRatings`

`myRating`과 `friendRatings`의 원소는 `RatingListResponse` 형식을 따른다.

### `POST /api/ratings`

평점 생성.

요청 헤더:

- `Idempotency-Key`

요청 본문 `RatingCreateRequest`:

- `restaurantId`
- `score`
- `review?`

리뷰 정책:

- 앞뒤 공백을 제거하고 연속 공백, 줄바꿈, Unicode 공백 구분자는 공백 하나로 정규화한다.
- 정규화 후 빈 리뷰는 `null`로 저장한다.
- 정규화된 리뷰는 최대 100자여야 한다.
- 설정된 금칙어가 포함되면 `400 PROHIBITED_REVIEW`를 반환한다.

응답 `RatingResponse`:

- `id`
- `restaurantId`
- `score`
- `review`
- `visitedAt`

### `PATCH /api/ratings/{ratingId}`

평점 수정.

요청 본문 `RatingUpdateRequest`:

- `score`
- `review?`

리뷰 정책은 평점 생성과 동일하게 적용한다.

응답 `RatingResponse`

### `DELETE /api/ratings/{ratingId}`

본인 평점 삭제.

응답은 성공 응답만 반환한다.

## 5. 지도

### `GET /api/map/ratings`

지도 영역의 평점 핀을 조회한다.

- 차단 또는 정지된 사용자의 평점은 제외한다.
- 지도 핀은 평균 점수와 `regionKey` 기준으로 화면에서 묶인다.

요청 쿼리:

- `bbox`: 필수
- `cursor?`
- `category?`
- `limit?`

응답 `MapRatingPageResponse`:

- `items`
- `nextCursor`
- `hasNext`

응답 아이템 `MapRatingPinResponse`:

- `restaurantId`
- `name`
- `category`
- `regionKey`
- `latitude`
- `longitude`
- `averageScore`

이 API는 지도 화면용 최소 정보만 내려준다.

- 핀 선택 후 필요한 식당 상세 데이터는 다른 API에서 가져온다.
- 길찾기와 카카오맵 열기는 iOS 클라이언트가 직접 처리한다.

## 6. 통합 평점 피드

### `GET /api/feed`

인증된 사용자가 작성한 평점과 현재 연결된 친구의 평점을 하나의 최신순 피드로 조회한다.

요청 쿼리:

- `cursor?`: 이전 페이지 마지막 항목의 `createdAt`, `id`를 인코딩한 불투명 Base64URL 값
- `size?`: 기본 20, 상한 50

정렬:

- `createdAt DESC`
- `id DESC`

조회 규칙:

- 내 평점과 현재 연결된 친구의 평점만 포함한다.
- 차단 관계, 정지된 프로필, 연결이 해제된 친구의 평점은 제외한다.
- 평점은 물리 삭제되므로 삭제된 평점은 자동으로 제외된다.
- 활동이 없으면 빈 `items`와 `hasNext: false`를 반환한다.

응답 `RatingFeedPageResponse`:

- `items`
- `nextCursor`
- `hasNext`

응답 아이템 `RatingFeedResponse`:

- `id`
- `isMine`
- `actor`: `id`, `nickname`, `avatarUrl`
- `restaurant`: `id`, `name`, `category`, `latitude`, `longitude`
- `score`
- `review`: 작성하지 않은 경우 `null`
- `visitedAt`: 한국 시간 기준 방문일
- `createdAt`
- `updatedAt`

잘못된 커서는 `400 Bad Request`를 반환한다.

## 7. 친구 활동 피드

### `GET /api/feed/friends`

인증된 사용자가 연결된 친구의 식당 평점을 최신순으로 조회한다.

- 차단 관계와 정지된 프로필의 평점은 제외한다.
- 평점 자체를 조회하므로 수정된 점수와 리뷰가 즉시 반영되고, 삭제된 평점은 보이지 않는다.

요청 쿼리:

- `cursor?`: 이전 페이지 마지막 평점 ID
- `limit?`: 기본 30, 상한 50

응답 `FriendRatingFeedPageResponse`:

- `items`
- `nextCursor`
- `hasNext`

응답 아이템 `FriendRatingFeedResponse`:

- `ratingId`
- `actor`: `id`, `nickname`, `avatarUrl`
- `restaurant`: `id`, `name`, `category`, `latitude`, `longitude`
- `score`
- `review`
- `createdAt`

## 8. 친구

### `GET /api/follows`

현재 사용자의 친구 목록을 조회한다.

- 정지된 프로필은 결과에서 제외한다.

응답 아이템 `FriendResponse`:

- `id`
- `nickname`
- `avatarUrl`

### `DELETE /api/follows/{friendProfileId}`

친구 관계를 해제한다.

- 친구 관계가 없어도 성공으로 응답한다.

### `POST /api/invites`

현재 활성 초대 링크를 생성하거나 조회한다.

- 활성 링크가 있으면 새 링크를 만들지 않고 기존 링크를 반환한다.
- 활성 링크는 철회되지 않았고, 만료되지 않았으며, 사용 횟수가 소진되지 않은 링크다.

### `GET https://matstar.kr/invite/{token}`

초대 링크 공개 랜딩 경로다.

- iOS에서 앱이 설치되어 있으면 Universal Link로 앱을 연다.
- 앱이 설치되지 않았거나 PC에서 열면 초대 안내 페이지를 반환한다.
- `{token}`은 URL 경로에 유지한다.
- Apple App Site Association 파일은 `https://matstar.kr/.well-known/apple-app-site-association`에서 인증·리다이렉트 없이 제공한다.

응답 `InviteLinkResponse`:

- `token`
- `expiresAt`
- `maxUses`
- `useCount`

### `GET /api/invites/current`

현재 사용자의 활성 초대 링크를 조회한다.

- 활성 링크가 없으면 `200 OK`와 `content: null`을 반환한다.
- 만료, 철회, 사용 횟수 소진 링크는 조회 결과에서 제외한다.

### `POST /api/invites/{token}/accept`

초대 링크를 수락한다.

- 이미 연결된 상태면 멱등 성공으로 처리한다.
- 만료/철회/사용 초과 링크는 `410 Gone`이다.

### `DELETE /api/invites/{token}`

초대 링크를 철회한다.

### `GET /api/blocks`

차단 목록을 조회한다.

- 정지된 프로필은 결과에서 제외한다.

응답 아이템 `BlockedProfileResponse`:

- `id`
- `nickname`
- `avatarUrl`

### `POST /api/blocks/{userId}`

사용자를 차단한다.

### `DELETE /api/blocks/{userId}`

사용자 차단을 해제한다.

## 8. 신고

### `POST /api/reports`

신고를 접수한다.

요청 본문 `ReportCreateRequest`:

- `targetType`: `USER` 또는 `RATING`
- `targetId`
- `reason`

신고는 저장 후 운영자가 검토한다.

- 신고 알림 메일은 신고 ID와 생성 시각만 포함하며, 신고자·대상·대상 스냅샷은 전달하지 않는다.

## 9. 운영자

관리자 API는 `MATSTAR_ADMIN_SESSION` HttpOnly 세션 쿠키로 인증한다. 관리자 로그인 외의 `/api/admin/**` 요청은 유효한 관리자 세션이 필요하다.

`POST`, `PUT`, `PATCH`, `DELETE` 요청은 세션 쿠키와 함께 로그인 응답의 `csrfToken`을 `X-CSRF-Token` 헤더로 전달해야 한다. `GET`과 로그인 요청은 CSRF 토큰 검증 대상이 아니다.

### `GET /admin`

Thymeleaf 기반 관리자 신고 운영 화면을 제공한다.

- 관리자 화면 셸은 공개 경로이며, 신고·사용자·평점 데이터는 관리자 API를 통해서만 조회한다.
- 로그인 후 받은 `csrfToken`은 브라우저 탭의 `sessionStorage`에 보관하고 상태 변경 요청에 사용한다.
- 운영 배포에서는 `admin.matstar.kr`을 Spring Boot 애플리케이션으로 프록시한다.

### `POST /api/admin/auth/login`

관리자 이메일과 비밀번호로 로그인하고 관리자 세션 쿠키를 발급한다.

요청 본문 `AdminLoginRequest`:

- `email`
- `password`

응답 `AdminSessionResponse`:

- `adminUserId`
- `email`
- `expiresAt`
- `csrfToken`: 관리자 웹이 상태 변경 요청의 `X-CSRF-Token` 헤더에 사용하는 세션별 토큰

### `POST /api/admin/auth/logout`

현재 관리자 세션을 폐기하고 세션 쿠키를 삭제한다.

### `GET /api/admin/auth/me`

현재 로그인한 관리자 정보를 조회한다.

### `PATCH /api/admin/profiles/{profileId}/suspend`

사용자 정지.

### `PATCH /api/admin/profiles/{profileId}/activate`

사용자 해제.

### `DELETE /api/admin/ratings/{ratingId}`

운영자가 평점을 물리 삭제한다. 신고된 평점 조치에 사용하며, 삭제된 평점은 평점 목록, 식당 상세, 지도 핀, 통합 평점 피드, 친구 활동 피드에서 즉시 제외된다.

- 존재하지 않는 평점은 `404 Not Found`를 반환한다.
- 연결된 신고 레코드는 운영 이력으로 유지한다. 신고 조치와 종료 처리는 `PATCH /api/admin/reports/{reportId}/resolve`를 사용한다.

### `GET /api/admin/reports`

신고 목록을 조회한다. `status` 기본값은 `PENDING`이며, 처리 대기 신고를 오래된 순으로 반환한다. 처리 완료 이력은 `status=RESOLVED` 또는 `status=DISMISSED`를 명시해 조회한다. `limit?`을 지원한다.

### `GET /api/admin/reports/{reportId}`

신고 상세와 대상 스냅샷, 처리 정보를 조회한다.

### `PATCH /api/admin/reports/{reportId}/resolve`

신고 대상 조치와 종료 상태 변경을 하나의 트랜잭션으로 처리한다.

- `PENDING` 신고만 대상 조치를 수행한다.
- 이미 종료된 신고의 같은 요청 또는 재시도는 기존 처리 결과를 반환하며 대상에 추가 조치하지 않는다.
- 대상 조치가 실패하면 신고 상태 변경도 함께 롤백된다.

요청 본문:

- `action`: `SUSPEND_PROFILE`, `DELETE_RATING`, `DISMISS`
- `resolutionNote?`: 종료 처리 메모

조치 규칙:

- `SUSPEND_PROFILE`: `USER` 신고만 허용하며 계정을 정지한 뒤 `RESOLVED`로 종료한다.
- `DELETE_RATING`: `RATING` 신고만 허용하며 평점을 삭제한 뒤 `RESOLVED`로 종료한다.
- `DISMISS`: 대상 조치 없이 `DISMISSED`로 종료한다.

### `GET /api/admin/prohibited-words`

금칙어 전체 목록을 조회한다. 비활성 금칙어도 포함한다.

응답 아이템 `ProhibitedWordResponse`:

- `id`
- `word`
- `active`
- `createdAt`
- `updatedAt`

### `POST /api/admin/prohibited-words`

금칙어를 활성 상태로 등록한다.

요청 본문:

- `word`

Unicode 공백과 대소문자를 정규화한 값이 이미 존재하면 `409 DUPLICATE_PROHIBITED_WORD`를 반환한다.

### `PATCH /api/admin/prohibited-words/{prohibitedWordId}`

금칙어 문구 또는 활성 상태를 수정한다.

요청 본문:

- `word?`
- `active?`

`word`, `active` 중 하나 이상을 전달해야 한다. 비활성 금칙어는 리뷰 검사에서 제외한다.
