# 위치 검색 API

`GET /api/locations/search`는 `query`로 행정구역·주소·지하철역을 검색합니다.

- `query`는 필수입니다.
- `latitude`와 `longitude`는 함께 전달하거나 둘 다 생략합니다.
- 좌표가 있으면 검색 결과의 `distanceMeters`를 계산합니다. 좌표가 없으면 `distanceMeters`는 `null`입니다.

위치 권한이 없는 사용자는 좌표를 생략해 지역을 검색한 뒤 결과를 선택해 지도를 열 수 있습니다.
