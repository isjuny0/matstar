package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.domain.LocationSearchCandidate;
import com.matstar.location.domain.LocationSearchGroup;
import com.matstar.location.domain.LocationSearchType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("위치 검색 서비스")
class LocationSearchServiceTest {

    @Mock
    private KakaoLocalLocationClient kakaoLocalLocationClient;

    @InjectMocks
    private LocationSearchService locationSearchService;

    @Test
    @DisplayName("행정구역과 지하철역, 주소를 우선순위에 맞춰 변환한다")
    void searchMapsCandidatesToResponsesInPriorityOrder() {
        // given
        when(kakaoLocalLocationClient.searchByAddress("대연동"))
                .thenReturn(List.of(
                        new LocationSearchCandidate(
                                LocationSearchType.ADDRESS,
                                "부산 남구 대연동 100",
                                "부산광역시 남구 대연동",
                                35.1341,
                                129.1001
                        ),
                        new LocationSearchCandidate(
                                LocationSearchType.ADMINISTRATIVE_AREA,
                                "대연동",
                                "부산광역시 남구",
                                35.1341,
                                129.1001
                        )
                ));
        when(kakaoLocalLocationClient.searchSubwayStations("대연동"))
                .thenReturn(List.of(new LocationSearchCandidate(
                        LocationSearchType.SUBWAY_STATION,
                        "대연역",
                        "부산광역시 남구 수영로",
                        35.1350,
                        129.0930
                )));

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("대연동", 35.1341, 129.1001);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).group()).isEqualTo(LocationSearchGroup.REGION);
        assertThat(responses.get(0).type()).isEqualTo(LocationSearchType.ADMINISTRATIVE_AREA);
        assertThat(responses.get(0).name()).isEqualTo("대연동");
        assertThat(responses.get(0).latitude()).isEqualTo(35.1341);
        assertThat(responses.get(0).longitude()).isEqualTo(129.1001);
        assertThat(responses.get(0).distanceMeters()).isEqualTo(0L);
        assertThat(responses.get(1).type()).isEqualTo(LocationSearchType.SUBWAY_STATION);
    }

    @Test
    @DisplayName("현재 위치가 없으면 거리를 계산하지 않는다")
    void searchWithoutCoordinatesOmitsDistance() {
        // given
        when(kakaoLocalLocationClient.searchByAddress("대연동"))
                .thenReturn(List.of(new LocationSearchCandidate(
                        LocationSearchType.ADMINISTRATIVE_AREA,
                        "대연동",
                        "부산광역시 남구",
                        35.1341,
                        129.1001
                )));
        when(kakaoLocalLocationClient.searchSubwayStations("대연동")).thenReturn(List.of());

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("대연동", null, null);

        // then
        assertThat(responses).singleElement().extracting(LocationSearchResponse::distanceMeters).isNull();
    }

    @Test
    @DisplayName("위도와 경도 중 하나만 전달하면 거부한다")
    void searchRejectsIncompleteCoordinates() {
        // when / then
        assertThatThrownBy(() -> locationSearchService.search("대연동", 35.1341, null))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(GlobalErrorCode.BAD_REQUEST);
    }

    @Test
    @DisplayName("지하철역은 주소보다 먼저 반환한다")
    void searchReturnsSubwayStationBeforeAddress() {
        // given
        when(kakaoLocalLocationClient.searchByAddress("서면역"))
                .thenReturn(List.of(new LocationSearchCandidate(
                        LocationSearchType.ADDRESS,
                        "부산 부산진구 부전동 537-9",
                        "부산광역시 부산진구 부전동",
                        35.1578,
                        129.0596
                )));
        when(kakaoLocalLocationClient.searchSubwayStations("서면역"))
                .thenReturn(List.of(new LocationSearchCandidate(
                        LocationSearchType.SUBWAY_STATION,
                        "서면역",
                        "부산광역시 부산진구 중앙대로",
                        35.1578,
                        129.0596
                )));

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("서면역", 35.1500, 129.0600);

        // then
        assertThat(responses).singleElement()
                .extracting(LocationSearchResponse::type, LocationSearchResponse::name)
                .containsExactly(LocationSearchType.SUBWAY_STATION, "서면역");
    }

    @Test
    @DisplayName("같은 유형의 결과는 카카오 관련도 순서를 유지한다")
    void searchKeepsKakaoOrderWithinSameType() {
        // given
        when(kakaoLocalLocationClient.searchByAddress("강남역"))
                .thenReturn(List.of());
        when(kakaoLocalLocationClient.searchSubwayStations("강남역"))
                .thenReturn(List.of(
                        new LocationSearchCandidate(
                                LocationSearchType.SUBWAY_STATION,
                                "강남역",
                                "서울특별시 강남구 강남대로",
                                37.4979,
                                127.0276
                        ),
                        new LocationSearchCandidate(
                                LocationSearchType.SUBWAY_STATION,
                                "강남구청역",
                                "서울특별시 강남구 학동로",
                                37.5172,
                                127.0411
                        )
                ));

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("강남역", 37.5000, 127.0300);

        // then
        assertThat(responses)
                .extracting(LocationSearchResponse::name)
                .containsExactly("강남역", "강남구청역");
    }

    @Test
    @DisplayName("공백 쿼리는 거부한다")
    void searchRejectsBlankQuery() {
        // when / then
        assertThatThrownBy(() -> locationSearchService.search("   ", 35.1341, 129.1001))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(GlobalErrorCode.BAD_REQUEST);
    }
}
