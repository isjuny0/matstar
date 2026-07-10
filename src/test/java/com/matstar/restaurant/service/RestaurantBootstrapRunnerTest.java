package com.matstar.restaurant.service;

import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("식당 초기 적재 실행기")
class RestaurantBootstrapRunnerTest {

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @Mock
    private RestaurantRefreshService restaurantRefreshService;

    @Mock
    private ApplicationArguments applicationArguments;

    @InjectMocks
    private RestaurantBootstrapRunner restaurantBootstrapRunner;

    @Test
    @DisplayName("기존 식당이 있으면 초기 적재를 건너뛴다")
    void skipsBootstrapWhenRestaurantsAlreadyExist() throws Exception {
        // given
        when(restaurantRepository.count()).thenReturn(1L);

        // when
        restaurantBootstrapRunner.run(applicationArguments);

        // then
        verify(kakaoLocalRestaurantClient, never()).searchNearby(anyDouble(), anyDouble(), eq(2_000), eq(15));
        verifyNoInteractions(restaurantRefreshService);
    }

    @Test
    @DisplayName("식당이 비어 있으면 시드 좌표를 조회해 저장한다")
    void bootstrapsRestaurantsWhenRepositoryIsEmpty() throws Exception {
        // given
        RestaurantEntity fetchedRestaurant = new RestaurantEntity(
                "KAKAO",
                "seed-place-1",
                "시드 식당",
                "한식",
                "부산",
                35.1341,
                129.1001
        );
        when(restaurantRepository.count()).thenReturn(0L);
        when(kakaoLocalRestaurantClient.searchNearby(35.1340317, 129.0999605, 2_000, 15))
                .thenReturn(List.of(fetchedRestaurant));

        // when
        restaurantBootstrapRunner.run(applicationArguments);

        // then
        verify(kakaoLocalRestaurantClient).searchNearby(35.1340317, 129.0999605, 2_000, 15);
        verify(restaurantRefreshService).syncFetchedRestaurants(List.of(fetchedRestaurant));
    }
}
