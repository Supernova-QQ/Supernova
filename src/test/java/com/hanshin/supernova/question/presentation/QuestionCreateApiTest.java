package com.hanshin.supernova.question.presentation;

import static com.hanshin.supernova.auth.AuthConstants.ACCESS_TOKEN_HEADER_KEY;
import static com.hanshin.supernova.support.QuestionTestFixture.aiRequestedQuestion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.answer.infrastructure.AiCommentRepository;
import com.hanshin.supernova.question.dto.request.QuestionRequest;
import com.hanshin.supernova.security.application.JwtService;
import com.hanshin.supernova.support.IntegrationTestSupport;
import com.hanshin.supernova.support.QuestionTestFixture;
import com.hanshin.supernova.user.domain.User;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@Import(QuestionTestFixture.class)
class QuestionCreateApiTest extends IntegrationTestSupport {

    private static final Duration GPT_LATENCY = Duration.ofSeconds(3);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private AiCommentRepository aiCommentRepository;
    @Autowired
    private QuestionTestFixture fixture;

    private User questioner;
    private Long commId;

    @BeforeEach
    void setUp() {
        fixture.ensureSystemUser();
        questioner = fixture.newUser();
        commId = fixture.newCommunity(questioner.getId()).getId();
    }

    @Test
    @DisplayName("질문 등록 API 는 GPT 응답(3초)을 기다리지 않고 바로 201 을 응답하고, AI 댓글은 이후에 생성된다")
    void createQuestionDoesNotWaitForGpt() throws Exception {
        QuestionRequest request = aiRequestedQuestion(commId);
        given(chatGptAPIManager.generateAiAnswer(eq(request.getTitle()), anyString())).willAnswer(inv -> {
            Thread.sleep(GPT_LATENCY.toMillis());
            return AiAnswerResponse.toResponse("AI 답변");
        });
        String token = jwtService.generateAccessToken(
                questioner.getId(), questioner.getEmail(), questioner.getAuthority().name());

        long start = System.nanoTime();
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header(ACCESS_TOKEN_HEADER_KEY, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

        Long questionId = questionIdOf(result);
        assertThat(elapsed).as("응답 시간").isLessThan(GPT_LATENCY);
        assertThat(aiCommentRepository.existsByQuestionId(questionId)).as("응답 직후에는 AI 댓글 없음").isFalse();

        assertThat(waitUntil(() -> aiCommentRepository.existsByQuestionId(questionId),
                GPT_LATENCY.plusSeconds(10))).as("GPT 응답 후 AI 댓글 생성").isTrue();
        System.out.println("[QuestionCreateApiTest] 질문 등록 응답 시간 = " + elapsed.toMillis() + "ms");
    }

    private Long questionIdOf(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.path("data").path("questionId").asLong();
    }
}
