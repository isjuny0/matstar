package com.matstar.rating;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.rating.repository.ProhibitedWordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.AdminTestSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("운영자 금칙어")
class AdminProhibitedWordControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProhibitedWordRepository prohibitedWordRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("delete from prohibited_words where normalized_word like '테스트%'");
    }

    @Test
    @DisplayName("금칙어를 등록하고 목록에서 조회할 수 있다")
    void createAndGetProhibitedWord() throws Exception {
        // given
        String requestBody = """
                {
                  "word": "  테스트금칙어\u00A0  문구  "
                }
                """;

        // when
        mockMvc.perform(post("/api/admin/prohibited-words")
                        .cookie(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.word").value("테스트금칙어 문구"))
                .andExpect(jsonPath("$.content.active").value(true));

        mockMvc.perform(get("/api/admin/prohibited-words")
                        .cookie(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.word == '테스트금칙어 문구')]").exists());
    }

    @Test
    @DisplayName("정규화 결과가 같은 금칙어는 중복 등록할 수 없다")
    void createProhibitedWordRejectsNormalizedDuplicate() throws Exception {
        // given
        createProhibitedWord("테스트중복 문구");

        // when
        mockMvc.perform(post("/api/admin/prohibited-words")
                        .cookie(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "word": "테스트중복\u00A0문구"
                                }
                                """))
                // then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PROHIBITED_WORD"));
    }

    @Test
    @DisplayName("금칙어를 비활성화할 수 있다")
    void updateProhibitedWordDeactivatesWord() throws Exception {
        // given
        JsonNode created = createProhibitedWord("테스트비활성화");
        Long prohibitedWordId = created.path("content").path("id").asLong();

        // when
        mockMvc.perform(patch("/api/admin/prohibited-words/{prohibitedWordId}", prohibitedWordId)
                        .cookie(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "active": false
                                }
                                """))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.active").value(false));

        assertThat(prohibitedWordRepository.findActiveNormalizedWords()).doesNotContain("테스트비활성화");
    }

    @Test
    @DisplayName("운영자 토큰이 없으면 금칙어를 관리할 수 없다")
    void createProhibitedWordRejectsMissingAdminToken() throws Exception {
        // when
        mockMvc.perform(post("/api/admin/prohibited-words")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "word": "테스트인증"
                                }
                                """))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private JsonNode createProhibitedWord(String word) throws Exception {
        String responseBody = mockMvc.perform(post("/api/admin/prohibited-words")
                        .cookie(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateRequest(word))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(responseBody);
    }

    private record CreateRequest(String word) {
    }
}
