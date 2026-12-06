package com.hanshin.supernova.orchestration.application;

import static com.hanshin.supernova.support.QuestionTestFixture.authUser;
import static com.hanshin.supernova.support.QuestionTestFixture.question;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.auth.model.AuthUser;
import com.hanshin.supernova.exception.rate_limit.RateLimitExceededException;
import com.hanshin.supernova.question.infrastructure.QuestionRepository;
import com.hanshin.supernova.support.IntegrationTestSupport;
import com.hanshin.supernova.support.QuestionTestFixture;
import com.hanshin.supernova.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(QuestionTestFixture.class)
class AiAnswerRateLimitTest extends IntegrationTestSupport {

    @Autowired
    private QuestionOrchestrator questionOrchestrator;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private QuestionTestFixture fixture;

    private User questioner;
    private Long commId;

    @BeforeEach
    void setUp() throws Exception {
        fixture.ensureSystemUser();
        questioner = fixture.newUser();
        commId = fixture.newCommunity(questioner.getId()).getId();
        given(chatGptAPIManager.generateAiAnswer(anyString(), anyString()))
                .willReturn(AiAnswerResponse.toResponse("AI 답변"));
    }

    @Test
    @DisplayName("AI 답변 요청이 하루 5회를 넘으면 질문 등록 요청에서 바로 예외가 나고 질문도 저장되지 않는다")
    void sixthAiRequestFailsSynchronously() {
        AuthUser user = authUser(questioner);
        for (int i = 0; i < 5; i++) {
            questionOrchestrator.createQuestionWithAiAnswer(user, question(commId, true));
        }
        long savedBefore = countQuestionsOf(questioner);

        assertThatThrownBy(() -> questionOrchestrator.createQuestionWithAiAnswer(user, question(commId, true)))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(countQuestionsOf(questioner)).as("한도 초과 시 질문 등록도 롤백").isEqualTo(savedBefore);
    }

    @Test
    @DisplayName("AI 답변을 요청하지 않은 질문은 한도와 무관하게 등록된다")
    void questionWithoutAiIsNotLimited() {
        AuthUser user = authUser(questioner);
        for (int i = 0; i < 6; i++) {
            questionOrchestrator.createQuestionWithAiAnswer(user, question(commId, false));
        }
        assertThat(countQuestionsOf(questioner)).isEqualTo(6);
    }

    private long countQuestionsOf(User user) {
        return questionRepository.findAll().stream()
                .filter(q -> q.getQuestionerId().equals(user.getId()))
                .count();
    }
}
