package com.matstar.restaurant;

import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RestaurantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @BeforeEach
    void setUp() {
        ratingRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();
        restaurantRepository.deleteAll();
    }

    @Test
    @WithMockUser
    void nearbyReturnsRestaurantsSortedByDistance() throws Exception {
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "p1",
                "가까운 식당",
                "한식",
                "서울",
                37.5665,
                126.9780
        ));
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "p2",
                "먼 식당",
                "한식",
                "서울",
                37.5765,
                126.9880
        ));

        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "2000")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content[0].name").value("가까운 식당"))
                .andExpect(jsonPath("$.content[0].distanceMeters").value(0))
                .andExpect(jsonPath("$.content[1].name").value("먼 식당"));

        assertThat(restaurantRepository.count()).isEqualTo(2);
    }

    @Test
    @WithMockUser
    void searchReturnsRestaurantsByKeyword() throws Exception {
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "p3",
                "국밥집",
                "한식",
                "부산",
                35.1796,
                129.0756
        ));
        restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "p4",
                "파스타집",
                "양식",
                "부산",
                35.1797,
                129.0757
        ));

        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "국밥")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("국밥집"));
    }

    @Test
    @WithMockUser
    void nearbyRejectsInvalidLimit() throws Exception {
        mockMvc.perform(get("/api/restaurants/nearby")
                        .param("latitude", "37.5665")
                        .param("longitude", "126.9780")
                        .param("radiusMeters", "2000")
                        .param("limit", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser
    void searchRejectsBlankQuery() throws Exception {
        mockMvc.perform(get("/api/restaurants/search")
                        .param("query", "   ")
                        .param("limit", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
