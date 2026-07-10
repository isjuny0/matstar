package com.matstar.restaurant.service;

import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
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
    private RestaurantRepository restaurantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @MockBean(name = "restaurantRefreshTaskExecutor")
    private TaskExecutor taskExecutor;

    @MockBean
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @BeforeEach
    void setUp() {
        ratingRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        restaurantRepository.deleteAll();
    }

    @Test
    @DisplayName("오래된 데이터면 주변 조회 시 갱신을 예약한다")
    void findNearbySchedulesRefreshWhenDataIsStale() {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "stale-1",
                "오래된 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        markStale(restaurant.getId());

        // when
        var responses = restaurantService.findNearby(37.5665, 126.9780, 1200, 10);
        var repeatedResponses = restaurantService.findNearby(37.56654, 126.97804, 1200, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(repeatedResponses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("오래된 식당");
        verify(taskExecutor, times(1)).execute(any(Runnable.class));
    }

    @Test
    @DisplayName("최신 데이터면 주변 조회 시 갱신을 예약하지 않는다")
    void findNearbyDoesNotScheduleRefreshWhenDataIsFresh() {
        // given
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "fresh-1",
                "최신 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));

        // when
        var responses = restaurantService.findNearby(37.5665, 126.9780, 1200, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("최신 식당");
        verify(taskExecutor, never()).execute(any(Runnable.class));
    }

    @Test
    @DisplayName("오래된 데이터면 검색 시 갱신을 예약한다")
    void searchSchedulesRefreshWhenDataIsStale() {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "stale-2",
                "국밥집",
                "한식",
                "부산",
                35.1796,
                129.0756
        ));
        markStale(restaurant.getId());

        // when
        var responses = restaurantService.search("국밥", 35.1796, 129.0756, 10);
        var repeatedResponses = restaurantService.search("국밥", 35.17964, 129.07564, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(repeatedResponses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("국밥집");
        verify(taskExecutor, times(1)).execute(any(Runnable.class));
    }

    @Test
    @DisplayName("최신 데이터면 검색 시 갱신을 예약하지 않는다")
    void searchDoesNotScheduleRefreshWhenDataIsFresh() {
        // given
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "fresh-2",
                "최신 국밥집",
                "한식",
                "부산",
                35.1796,
                129.0756
        ));

        // when
        var responses = restaurantService.search("국밥", 35.1796, 129.0756, 10);

        // then
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).name()).isEqualTo("최신 국밥집");
        verify(taskExecutor, never()).execute(any(Runnable.class));
    }

    @Test
    @DisplayName("검색어 결과가 없으면 현재 위치와 무관하게 키워드만으로 재조회한다")
    void searchRefreshesWithoutLocationBias() {
        // given
        RestaurantEntity fartherRestaurant = new RestaurantEntity(
                "KAKAO",
                "remote-1",
                "국밥집A",
                "한식",
                "부산",
                35.1400,
                129.1100
        );
        RestaurantEntity nearerRestaurant = new RestaurantEntity(
                "KAKAO",
                "remote-2",
                "국밥집B",
                "한식",
                "부산",
                35.1341,
                129.1001
        );
        when(kakaoLocalRestaurantClient.searchByKeyword("국밥", 10))
                .thenReturn(List.of(fartherRestaurant, nearerRestaurant));

        // when
        var responses = restaurantService.search("국밥", 35.1340317, 129.0999605, 10);

        // then
        assertThat(responses).hasSize(2);
        assertThat(responses.get(0).name()).isEqualTo("국밥집B");
        assertThat(responses.get(1).name()).isEqualTo("국밥집A");
        verify(kakaoLocalRestaurantClient).searchByKeyword("국밥", 10);
    }

    @Test
    @DisplayName("실행 거절이 나면 다음 요청에서 다시 갱신을 시도한다")
    void schedulesRefreshAgainWhenExecutorRejectsFirstAttempt() {
        // given
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "stale-3",
                "거절된 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        markStale(restaurant.getId());

        doThrow(new RejectedExecutionException("queue full"))
                .doNothing()
                .when(taskExecutor).execute(any(Runnable.class));

        // when
        var firstResponses = restaurantService.findNearby(37.5665, 126.9780, 1000, 11);
        var secondResponses = restaurantService.findNearby(37.56654, 126.97804, 1000, 11);

        // then
        assertThat(firstResponses).hasSize(1);
        assertThat(secondResponses).hasSize(1);
        verify(taskExecutor, times(2)).execute(any(Runnable.class));
    }

    private void markStale(Long restaurantId) {
        jdbcTemplate.update(
                "update restaurants set updated_at = ? where id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(8))),
                restaurantId
        );
    }
}
