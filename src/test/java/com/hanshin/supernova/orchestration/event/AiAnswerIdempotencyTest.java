package com.hanshin.supernova.orchestration.event;

import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_QUESTION_ID;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_USER_ID;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.STREAM_KEY;
import static com.hanshin.supernova.support.QuestionTestFixture.aiRequestedQuestion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.answer.infrastructure.AiCommentRepository;
import com.hanshin.supernova.auth.model.AuthUserImpl;
import com.hanshin.supernova.news.infrastructure.NewsRepository;
import com.hanshin.supernova.orchestration.application.AiAnswerResultWriter;
import com.hanshin.supernova.orchestration.application.QuestionOrchestrator;
import com.hanshin.supernova.question.domain.Question;
import com.hanshin.supernova.question.infrastructure.QuestionRepository;
import com.hanshin.supernova.support.IntegrationTestSupport;
import com.hanshin.supernova.support.QuestionTestFixture;
import com.hanshin.supernova.user.domain.User;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;

@Import(QuestionTestFixture.class)
class AiAnswerIdempotencyTest extends IntegrationTestSupport {

    @Autowired
    private QuestionOrchestrator questionOrchestrator;
    @Autowired
    private AiAnswerResultWriter aiAnswerResultWriter;
    @Autowired
    private AiCommentRepository aiCommentRepository;
    @Autowired
    private NewsRepository newsRepository;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private StringRedisTemplate redisTemplate;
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
    @DisplayName("같은 질문 메시지가 두 번 전달돼도 AI 댓글과 알림은 한 번만 생기고 GPT 도 한 번만 호출된다")
    void duplicatedMessageIsProcessedOnce() throws Exception {
        Long questionId = questionOrchestrator.createQuestionWithAiAnswer(
                authUser(), aiRequestedQuestion(commId)).getQuestionId();
        assertThat(waitUntil(() -> aiCommentRepository.existsByQuestionId(questionId),
                Duration.ofSeconds(10))).isTrue();

        // 재전달 상황을 흉내 내기 위해 같은 내용의 메시지를 한 번 더 넣는다.
        redisTemplate.opsForStream().add(StreamRecords.string(Map.of(
                FIELD_QUESTION_ID, String.valueOf(questionId),
                FIELD_USER_ID, String.valueOf(questioner.getId()))).withStreamKey(STREAM_KEY));

        verify(aiAnswerEventHandler, timeout(10_000).times(2)).handle(eq(questionId), any());
        assertThat(aiCommentRepository.findAll())
                .filteredOn(c -> c.getQuestionId().equals(questionId)).hasSize(1);
        assertThat(newsRepository.findAllByReceiverIdOrderByCreatedAtDesc(questioner.getId())).hasSize(1);
        verify(chatGptAPIManager, times(1)).generateAiAnswer(anyString(), anyString());
    }

    @Test
    @DisplayName("존재 확인을 동시에 통과하더라도 question_id 유니크 제약이 두 번째 저장을 막는다")
    void uniqueConstraintBlocksSecondSave() {
        Question question = questionRepository.save(Question.builder()
                .title("제목").content("내용").questionerId(questioner.getId()).commId(commId).build());

        aiAnswerResultWriter.save(question, "첫 번째");

        assertThatThrownBy(() -> aiAnswerResultWriter.save(question, "두 번째"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(newsRepository.findAllByReceiverIdOrderByCreatedAtDesc(questioner.getId()))
                .as("AI 댓글 저장이 실패하면 알림도 함께 롤백된다").hasSize(1);
    }

    private AuthUserImpl authUser() {
        return new AuthUserImpl(questioner.getId(), questioner.getEmail(), null, questioner.getAuthority());
    }
}
