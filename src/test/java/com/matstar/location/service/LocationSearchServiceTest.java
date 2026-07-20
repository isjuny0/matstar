package com.matstar.location.service;

import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.domain.LocationSearchCandidate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("위치 검색 서비스")
class LocationSearchServiceTest {

    @Autowired
    private LocationSearchService locationSearchService;

    @MockBean
    private KakaoLocalLocationClient kakaoLocalLocationClient;

    @Test
    @DisplayName("위치 검색은 주소 결과와 키워드 결과를 합쳐 반환한다")
    void searchCombinesAddressAndKeywordResults() {
        // given
        LocationSearchCandidate addressCandidate = new LocationSearchCandidate(
                "부산 남구 용소로 34번길 17",
                null,
                "부산 남구 용소로 34번길 17",
                35.1341,
                129.1001
        );
        LocationSearchCandidate keywordCandidate = new LocationSearchCandidate(
                "부산국밥",
                "음식점 > 한식",
                "부산 남구 대연동 123-4",
                35.1796,
                129.0756
        );
        when(kakaoLocalLocationClient.searchByAddress("부산 남구", 15))
                .thenReturn(List.of(addressCandidate));
        when(kakaoLocalLocationClient.searchByKeyword("부산 남구", 15))
                .thenReturn(List.of(keywordCandidate));

        // when
        List<LocationSearchResponse> responses = locationSearchService.search("부산 남구", 15);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).name()).isEqualTo("부산 남구 용소로 34번길 17");
        assertThat(responses.get(1).name()).isEqualTo("부산국밥");
        verify(kakaoLocalLocationClient).searchByAddress("부산 남구", 15);
        verify(kakaoLocalLocationClient).searchByKeyword("부산 남구", 15);
    }

    @Test
    @DisplayName("위치 검색은 잘못된 쿼리를 거부한다")
    void searchRejectsBlankQuery() {
        // when / then
        assertThatThrownBy(() -> locationSearchService.search("   ", 10))
                .isInstanceOf(com.matstar.global.exception.ApiException.class)
                .hasMessage("잘못된 요청입니다.");
    }
}
