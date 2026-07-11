package com.matstar.restaurant.service;

import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("식당 서비스")
class RestaurantServiceTest {

    @Autowired
    private RestaurantService restaurantService;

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
    }

    @Test
    @DisplayName("주변 식당 조회는 카카오 결과를 그대로 저장하고 반환한다")
    void findNearbyUsesKakaoResults() {
        // given
        RestaurantEntity firstRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-1",
                "가까운 식당",
                "한식",
                "부산",
                35.1341,
                129.1001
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
        var responses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).name()).isEqualTo("가까운 식당");
        assertThat(responses.get(1).name()).isEqualTo("먼 식당");
        assertThat(restaurantRepository.count()).isEqualTo(2);
        verify(kakaoLocalRestaurantClient).searchNearby(35.1340317, 129.0999605, 2000, 10);
    }

    @Test
    @DisplayName("기존 식당이 다시 조회되면 응답에는 저장된 식당의 id가 포함된다")
    void findNearbyReturnsSavedRestaurantIdWhenRestaurantAlreadyExists() {
        // given
        RestaurantEntity savedRestaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "nearby-1",
                "이전 식당명",
                "한식",
                "부산",
                35.1341,
                129.1001
        ));
        RestaurantEntity fetchedRestaurant = new RestaurantEntity(
                "KAKAO",
                "nearby-1",
                "갱신된 식당명",
                "한식",
                "부산",
                35.1342,
                129.1002
        );
        when(kakaoLocalRestaurantClient.searchNearby(35.1340317, 129.0999605, 2000, 10))
                .thenReturn(List.of(fetchedRestaurant));

        // when
        var responses = restaurantService.findNearby(35.1340317, 129.0999605, 2000, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).id()).isEqualTo(savedRestaurant.getId());
        assertThat(responses.get(0).name()).isEqualTo("갱신된 식당명");
        verify(kakaoLocalRestaurantClient).searchNearby(35.1340317, 129.0999605, 2000, 10);
    }

    @Test
    @DisplayName("검색은 현재 위치를 함께 보내 카카오 결과를 그대로 저장하고 반환한다")
    void searchUsesKakaoResultsWithCurrentLocation() {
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
        var responses = restaurantService.search("국밥", 35.1796, 129.0756, 10);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).name()).isEqualTo("국밥집A");
        assertThat(responses.get(1).name()).isEqualTo("국밥집B");
        assertThat(restaurantRepository.count()).isEqualTo(2);
        verify(kakaoLocalRestaurantClient).searchByKeyword("국밥", 35.1796, 129.0756, 10);
    }
}
