package com.matstar.restaurant.service;

import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import com.matstar.support.TestDatabaseCleaner;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("식당 서비스")
class RestaurantServiceTest {

    @Autowired
    private RestaurantService restaurantService;

    @SpyBean
    private RestaurantRepository restaurantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("주변 식당 조회는 같은 요청이 반복되면 매번 Kakao를 호출한다")
    void findNearbyCallsKakaoEveryTime() {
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
        verify(kakaoLocalRestaurantClient, times(2)).searchNearby(35.1340317, 129.0999605, 2000, 10);
    }

    @Test
    @DisplayName("주변 식당 조회는 요청 기준 거리로 다시 정렬한다")
    void findNearbySortsResultsByRecalculatedDistance() {
        // given
        RestaurantEntity farRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-far",
                "먼 식당",
                "양식",
                "부산",
                35.1400,
                129.1100
        );
        RestaurantEntity nearRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-near",
                "가까운 식당",
                "한식",
                "부산",
                35.1340317,
                129.0999605
        );
        when(kakaoLocalRestaurantClient.searchNearby(35.1340317, 129.0999605, 2000, 10))
                .thenReturn(List.of(farRestaurant, nearRestaurant));

        // when
        var responses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).providerPlaceId()).isEqualTo("nearby-near");
        assertThat(responses.get(1).providerPlaceId()).isEqualTo("nearby-far");
        assertThat(responses.get(0).distanceMeters()).isLessThan(responses.get(1).distanceMeters());
        verify(kakaoLocalRestaurantClient, times(1)).searchNearby(35.1340317, 129.0999605, 2000, 10);
    }

    @Test
    @DisplayName("주변 식당 조회는 좌표가 달라지면 매번 Kakao를 호출한다")
    void findNearbyCallsKakaoForDifferentCoordinates() {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-first",
                "가까운 식당",
                "한식",
                "부산",
                35.1340317,
                129.0999605
        );
        RestaurantEntity secondRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-second",
                "다른 식당",
                "양식",
                "부산",
                35.1340399,
                129.0999699
        );
        when(kakaoLocalRestaurantClient.searchNearby(35.1340317, 129.0999605, 2000, 10))
                .thenReturn(List.of(firstRestaurant));
        when(kakaoLocalRestaurantClient.searchNearby(35.1340399, 129.0999699, 2000, 10))
                .thenReturn(List.of(secondRestaurant));

        // when
        var firstResponses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);
        var secondResponses = restaurantService.findNearby(35.1340399, 129.0999699, 2000, 10);

        // then
        assertThat(firstResponses).hasSize(1);
        assertThat(secondResponses).hasSize(1);
        assertThat(firstResponses.get(0).providerPlaceId()).isEqualTo("nearby-first");
        assertThat(secondResponses.get(0).providerPlaceId()).isEqualTo("nearby-second");
        assertThat(restaurantRepository.count()).isZero();
        verify(kakaoLocalRestaurantClient, times(1)).searchNearby(35.1340317, 129.0999605, 2000, 10);
        verify(kakaoLocalRestaurantClient, times(1)).searchNearby(35.1340399, 129.0999699, 2000, 10);
    }

    @Test
    @DisplayName("검색 결과는 같은 요청이 반복되면 매번 Kakao를 호출한다")
    void searchCallsKakaoEveryTime() {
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
        verify(kakaoLocalRestaurantClient, times(2)).searchByKeyword("국밥", 35.1796, 129.0756, 10);
    }

    @Test
    @DisplayName("검색 결과는 서로 다른 좌표면 각각 Kakao를 호출한다")
    void searchCallsKakaoForDifferentCoordinates() {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-first",
                "국밥집A",
                "한식",
                "부산",
                35.1800,
                129.0760
        );
        RestaurantEntity secondRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-second",
                "국밥집B",
                "한식",
                "부산",
                35.1801,
                129.0761
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", 35.17961, 129.07561, 10))
                .thenReturn(List.of(firstRestaurant));
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", 35.17964, 129.07564, 10))
                .thenReturn(List.of(secondRestaurant));

        // when
        var firstResponses = restaurantService.search("국밥", 35.17961, 129.07561, 10);
        var secondResponses = restaurantService.search("국밥", 35.17964, 129.07564, 10);

        // then
        assertThat(firstResponses).hasSize(1);
        assertThat(secondResponses).hasSize(1);
        assertThat(firstResponses.get(0).providerPlaceId()).isEqualTo("search-first");
        assertThat(secondResponses.get(0).providerPlaceId()).isEqualTo("search-second");
        assertThat(restaurantRepository.count()).isZero();
        verify(kakaoLocalRestaurantClient, times(1)).searchByKeyword("국밥", 35.17961, 129.07561, 10);
        verify(kakaoLocalRestaurantClient, times(1)).searchByKeyword("국밥", 35.17964, 129.07564, 10);
    }

    @Test
    @DisplayName("검색은 좌표 없이도 Kakao 키워드 검색을 호출한다")
    void searchCallsKakaoWithoutCoordinates() {
        // given
        RestaurantEntity restaurant = new RestaurantEntity(
                "KAKAO",
                "search-null",
                "국밥집",
                "한식",
                "부산",
                35.1796,
                129.0756
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", null, null, 10))
                .thenReturn(List.of(restaurant));

        // when
        var responses = restaurantService.search("국밥", null, null, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).providerPlaceId()).isEqualTo("search-null");
        assertThat(responses.get(0).distanceMeters()).isNull();
        verify(kakaoLocalRestaurantClient, times(1)).searchByKeyword("국밥", null, null, 10);
    }

    @Test
    @DisplayName("검색은 식당명 또는 세부 카테고리에 검색어가 일치하는 결과만 반환한다")
    void searchReturnsOnlyResultsMatchingNameOrCategory() {
        // given
        RestaurantEntity nameMatchedRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-name-match",
                "부산돼지국밥",
                "음식점 > 한식 > 국밥",
                "부산",
                35.1796,
                129.0756
        );
        RestaurantEntity categoryMatchedRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-category-match",
                "맛있는 한 끼",
                "음식점 > 한식 > 국밥",
                "부산",
                35.1800,
                129.0760
        );
        RestaurantEntity unrelatedRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-unrelated",
                "별미해장국",
                "음식점 > 한식 > 해장국",
                "부산",
                35.1801,
                129.0761
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국 밥", null, null, 10))
                .thenReturn(List.of(nameMatchedRestaurant, categoryMatchedRestaurant, unrelatedRestaurant));

        // when
        var responses = restaurantService.search("국 밥", null, null, 10);

        // then
        assertThat(responses)
                .extracting(response -> response.providerPlaceId())
                .containsExactly("search-name-match", "search-category-match");
    }

    @Test
    @DisplayName("검색어와 일치하는 음식점이 없으면 빈 목록을 반환한다")
    void searchReturnsEmptyListWhenNoRestaurantMatchesQuery() {
        // given
        RestaurantEntity unrelatedRestaurant = new RestaurantEntity(
                "KAKAO",
                "search-unrelated",
                "별미해장국",
                "음식점 > 한식 > 해장국",
                "부산",
                35.1801,
                129.0761
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("스타벅스", null, null, 10))
                .thenReturn(List.of(unrelatedRestaurant));

        // when
        var responses = restaurantService.search("스타벅스", null, null, 10);

        // then
        assertThat(responses).isEmpty();
    }

    @Test
    @DisplayName("선택한 식당만 저장되고 응답에는 식당 id가 포함된다")
    void resolvePersistsSelectedRestaurantOnly() {
        // given
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "resolve-1",
                "선택한 식당",
                "음식점 > 한식 > 국밥",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1341,
                129.1001
        );

        // when
        var response = restaurantService.resolve(request);

        // then
        assertThat(response.id()).isNotNull();
        assertThat(response.name()).isEqualTo("선택한 식당");
        assertThat(restaurantRepository.count()).isEqualTo(1);
        var savedRestaurant = restaurantRepository.findAll().get(0);
        assertThat(savedRestaurant.getProviderPlaceId()).isEqualTo("resolve-1");
        assertThat(savedRestaurant.getName()).isEqualTo("선택한 식당");
        assertThat(savedRestaurant.getCategory()).isEqualTo("한식 > 국밥");
        assertThat(savedRestaurant.getCategoryKey()).isEqualTo("한식");
        assertThat(savedRestaurant.getAddress()).isEqualTo("부산 남구 용소로 34번길 17");
        assertThat(savedRestaurant.getCadastralAddress()).isEqualTo("부산 남구 대연동 123-4");
    }

    @Test
    @DisplayName("동일 식당 저장 충돌은 기존 식당을 재조회해 처리한다")
    void resolveReusesExistingRestaurantWhenInsertConflicts() {
        // given
        RestaurantEntity existingRestaurant = restaurantRepository.saveAndFlush(
                new RestaurantEntity(
                        "KAKAO",
                        "resolve-1",
                        "선택한 식당",
                        "한식",
                        "부산 남구 용소로 34번길 17",
                        "부산 남구 대연동 123-4",
                        35.1341,
                        129.1001
                )
        );
        RestaurantResolveRequest request = new RestaurantResolveRequest(
                "KAKAO",
                "resolve-1",
                "선택한 식당",
                "한식",
                "부산 남구 용소로 34번길 17",
                "부산 남구 대연동 123-4",
                35.1341,
                129.1001
        );
        doReturn(Optional.empty())
                .doReturn(Optional.of(existingRestaurant))
                .when(restaurantRepository)
                .findByProviderAndProviderPlaceId("KAKAO", "resolve-1");
        doThrow(new DataIntegrityViolationException("duplicate"))
                .when(restaurantRepository)
                .saveAndFlush(any(RestaurantEntity.class));

        // when
        var response = restaurantService.resolve(request);

        // then
        assertThat(response.id()).isEqualTo(existingRestaurant.getId());
        assertThat(response.name()).isEqualTo("선택한 식당");
        assertThat(restaurantRepository.count()).isEqualTo(1);
        verify(restaurantRepository, times(2)).findByProviderAndProviderPlaceId("KAKAO", "resolve-1");
    }

}
