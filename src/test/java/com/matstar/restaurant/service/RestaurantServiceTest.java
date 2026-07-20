package com.matstar.restaurant.service;

import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("식당 서비스")
class RestaurantServiceTest {

    @Autowired
    private RestaurantService restaurantService;

    @Autowired
    private RestaurantSearchCacheService restaurantSearchCacheService;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @MockBean
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @BeforeEach
    void setUp() {
        ratingRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        restaurantRepository.deleteAll();
        restaurantSearchCacheService.clear();
    }

    @Test
    @DisplayName("주변 식당 조회는 검색 응답만 캐시하고 DB에는 저장하지 않는다")
    void findNearbyCachesResultsWithoutSavingToDatabase() {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-1",
                "가까운 식당",
                "한식",
                "부산",
                35.1340317,
                129.0999605
        );
        RestaurantEntity secondRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-2",
                "먼 식당",
                "양식",
                "부산",
                35.1400,
                129.1100
        );
        when(kakaoLocalRestaurantClient.searchNearby(35.1340317, 129.0999605, 2000, 10))
                .thenReturn(List.of(firstRestaurant, secondRestaurant));

        // when
        var firstResponses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);
        var secondResponses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);

        // then
        assertThat(firstResponses).hasSize(2);
        assertThat(firstResponses).isEqualTo(secondResponses);
        assertThat(firstResponses.get(0).providerPlaceId()).isEqualTo("nearby-1");
        assertThat(firstResponses.get(0).distanceMeters()).isEqualTo(0);
        assertThat(restaurantRepository.count()).isZero();
        verify(kakaoLocalRestaurantClient, times(1)).searchNearby(35.1340317, 129.0999605, 2000, 10);
    }

    @Test
    @DisplayName("검색 결과도 동일 조건이면 캐시를 재사용한다")
    void searchReusesCachedResults() {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-1",
                "국밥집A",
                "한식",
                "부산",
                35.1800,
                129.0760
        );
        RestaurantEntity secondRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-2",
                "국밥집B",
                "한식",
                "부산",
                35.1810,
                129.0770
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", 35.1796, 129.0756, 10))
                .thenReturn(List.of(firstRestaurant, secondRestaurant));

        // when
        var firstResponses = restaurantService.search("국밥", 35.1796, 129.0756, 10);
        var secondResponses = restaurantService.search("국밥", 35.1796, 129.0756, 10);

        // then
        assertThat(firstResponses).hasSize(2);
        assertThat(firstResponses).isEqualTo(secondResponses);
        assertThat(firstResponses.get(0).providerPlaceId()).isEqualTo("search-1");
        assertThat(restaurantRepository.count()).isZero();
        verify(kakaoLocalRestaurantClient, times(1)).searchByKeyword("국밥", 35.1796, 129.0756, 10);
    }

    @Test
    @DisplayName("선택한 식당만 저장되고 응답에는 식당 id가 포함된다")
    void resolvePersistsSelectedRestaurantOnly() {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "resolve-1",
                "선택한 식당",
                "한식",
                "가짜 주소",
                "가짜 지번 주소",
                35.1341,
                129.1001
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("선택한 식당", 35.1341, 129.1001, 15))
                .thenReturn(List.of(new RestaurantEntity(
                        "KAKAO",
                        "resolve-1",
                        "카카오 식당명",
                        "일식",
                        "실제 도로명 주소",
                        "실제 지번 주소",
                        35.1345,
                        129.1005
                )));

        // when
        var response = restaurantService.resolve(request);

        // then
        assertThat(response.id()).isNotNull();
        assertThat(response.name()).isEqualTo("카카오 식당명");
        assertThat(restaurantRepository.count()).isEqualTo(1);
        var savedRestaurant = restaurantRepository.findAll().get(0);
        assertThat(savedRestaurant.getName()).isEqualTo("카카오 식당명");
        assertThat(savedRestaurant.getCategory()).isEqualTo("일식");
        assertThat(savedRestaurant.getAddress()).isEqualTo("실제 도로명 주소");
        assertThat(savedRestaurant.getCadastralAddress()).isEqualTo("실제 지번 주소");
    }

    @Test
    @DisplayName("카카오 결과에 providerPlaceId가 없으면 저장하지 않는다")
    void resolveRejectsMismatchedProviderPlaceId() {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "resolve-1",
                "선택한 식당",
                "한식",
                "가짜 주소",
                "가짜 지번 주소",
                35.1341,
                129.1001
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("선택한 식당", 35.1341, 129.1001, 15))
                .thenReturn(List.of(new RestaurantEntity(
                        "KAKAO",
                        "other-place-id",
                        "카카오 식당명",
                        "일식",
                        "실제 도로명 주소",
                        "실제 지번 주소",
                        35.1345,
                        129.1005
                )));

        // when
        assertThatThrownBy(() -> restaurantService.resolve(request))
                // then
                .isInstanceOf(com.matstar.global.exception.ApiException.class);

        assertThat(restaurantRepository.count()).isZero();
    }
}
