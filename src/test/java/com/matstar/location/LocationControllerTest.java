package com.matstar.location;

import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.service.LocationSearchService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("위치 컨트롤러")
class LocationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LocationSearchService locationSearchService;

    @Test
    @WithMockUser
    @DisplayName("주소 검색 결과를 반환한다")
    void searchReturnsLocations() throws Exception {
        // given
        when(locationSearchService.search("부산 남구"))
                .thenReturn(List.of(new LocationSearchResponse("부산 남구 대연동", 35.1341, 129.1001)));

        // when
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "부산 남구"))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content[0].name").value("부산 남구 대연동"))
                .andExpect(jsonPath("$.content[0].latitude").value(35.1341))
                .andExpect(jsonPath("$.content[0].longitude").value(129.1001));

        verify(locationSearchService).search("부산 남구");
    }

    @Test
    @WithMockUser
    @DisplayName("주소 검색은 공백 쿼리를 거부한다")
    void searchRejectsBlankQuery() throws Exception {
        // when
        mockMvc.perform(get("/api/locations/search")
                        .param("query", "   "))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
