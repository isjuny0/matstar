# 초대 링크 수락 API

`POST /api/invites/{token}/accept`는 인증된 사용자의 초대 링크를 처리한다.

- 새 친구 관계를 만들면 `200 OK`와 `content.newlyConnected: true`를 반환한다.
- 이미 친구면 링크가 만료·철회·소진되었더라도 멱등 성공으로 처리하고 `content.newlyConnected: false`를 반환한다. 이 경우 사용 횟수는 늘지 않는다.
- 자신의 링크면 `400 OWN_INVITE_LINK`를 반환한다.
- 아직 친구가 아닌 사용자가 만료·철회·소진된 링크를 열면 각각 `410 INVITE_LINK_EXPIRED`, `INVITE_LINK_REVOKED`, `INVITE_LINK_EXHAUSTED`를 반환한다.
