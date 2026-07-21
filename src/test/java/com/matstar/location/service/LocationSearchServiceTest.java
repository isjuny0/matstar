package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.domain.LocationSearchCandidate;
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
    @DisplayName("주소 검색 결과를 응답 DTO로 변환한다")
    void searchMapsCandidatesToResponses() {
        // given
        when(kakaoLocalLocationClient.searchByAddress("부산 남구"))
                .thenReturn(List.of(
                        new LocationSearchCandidate("부산 남구 대연동", 35.1341, 129.1001),
                        new LocationSearchCandidate("부산 남구 용호동", 35.1200, 129.1100)
                ));

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("부산 남구", 35.1341, 129.1001);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).name()).isEqualTo("부산 남구 대연동");
        assertThat(responses.get(0).latitude()).isEqualTo(35.1341);
        assertThat(responses.get(0).longitude()).isEqualTo(129.1001);
        assertThat(responses.get(0).distanceMeters()).isEqualTo(0L);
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
