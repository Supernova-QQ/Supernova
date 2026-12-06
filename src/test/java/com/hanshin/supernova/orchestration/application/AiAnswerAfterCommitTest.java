package com.hanshin.supernova.orchestration.application;

import static com.hanshin.supernova.support.QuestionTestFixture.aiRequestedQuestion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;

import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.ai_comment.util.ChatGptAPIManager;
import com.hanshin.supernova.answer.application.AiCommentService;
import com.hanshin.supernova.answer.infrastructure.AiCommentRepository;
import com.hanshin.supernova.auth.model.AuthUser;
import com.hanshin.supernova.community.domain.Community;
import com.hanshin.supernova.exception.dto.ErrorType;
import com.hanshin.supernova.exception.question.QuestionInvalidException;
import com.hanshin.supernova.support.IntegrationTestSupport;
import com.hanshin.supernova.support.QuestionTestFixture;
import com.hanshin.supernova.user.domain.User;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 버그 재현: 질문 저장이 커밋되기 전에 다른 스레드가 AI 댓글을 저장하려고 질문을 조회하면
 * QUESTION_NOT_FOUND 로 실패하고, 그 예외가 삼켜져 AI 댓글이 영영 생기지 않는다.
 *
 * 커밋 지연 방법: 바깥 트랜잭션(TransactionTemplate) 안에서 질문 등록을 호출해 오케스트레이터의 트랜잭션이
 * 바깥 트랜잭션에 합류하게 하고, AI 댓글 저장 시도가 끝날 때까지(최대 3초) 커밋을 미룬다.
 */
@Import(QuestionTestFixture.class)
class AiAnswerAfterCommitTest extends IntegrationTestSupport {

    private static final Duration MAX_COMMIT_DELAY = Duration.ofSeconds(3);

    @Autowired
    private QuestionOrchestrator questionOrchestrator;
    @Autowired
    private AiCommentRepository aiCommentRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private QuestionTestFixture fixture;

    @MockBean
    private ChatGptAPIManager chatGptAPIManager;
    @SpyBean
    private AiCommentService aiCommentService;

    private User questioner;
    private Community community;

    @BeforeEach
    void setUp() throws Exception {
        fixture.ensureSystemUser();
        questioner = fixture.newUser();
        community = fixture.newCommunity(questioner.getId());
        given(chatGptAPIManager.generateAiAnswer(anyString(), anyString()))
                .willReturn(AiAnswerResponse.toResponse("엽록체에서 빛에너지를 이용해..."));
    }

    @Test
    @DisplayName("질문 커밋이 늦어져도 AI 댓글 저장은 QUESTION_NOT_FOUND 없이 성공한다")
    void aiCommentIsCreatedEvenIfCommitIsDelayed() {
        List<Throwable> aiCommentErrors = new CopyOnWriteArrayList<>();
        CountDownLatch aiCommentAttempted = new CountDownLatch(1);
        doAnswer(invocation -> {
            try {
                return invocation.callRealMethod();
            } catch (Throwable t) {
                aiCommentErrors.add(t);
                throw t;
            } finally {
                aiCommentAttempted.countDown();
            }
        }).when(aiCommentService).createAiComment(any());

        AuthUser user = questioner::getId;
        TransactionTemplate outerTx = new TransactionTemplate(transactionManager);

        Long questionId = outerTx.execute(status -> {
            Long id = questionOrchestrator
                    .createQuestionWithAiAnswer(user, aiRequestedQuestion(community.getId()))
                    .getQuestionId();
            // 커밋 지연: AI 댓글 저장 시도가 끝날 때까지(최대 3초) 트랜잭션을 열어 둔다.
            awaitQuietly(aiCommentAttempted);
            return id;
        });

        boolean created = waitUntil(
                () -> aiCommentRepository.findByQuestionId(questionId).isPresent(),
                Duration.ofSeconds(10));

        assertThat(aiCommentErrors)
                .as("AI 댓글 저장 중 발생한 예외")
                .noneMatch(t -> t instanceof QuestionInvalidException e
                        && e.getErrorType() == ErrorType.QUESTION_NOT_FOUND_ERROR);
        assertThat(aiCommentErrors).isEmpty();
        assertThat(created).as("커밋 후 AI 댓글 생성 여부").isTrue();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(MAX_COMMIT_DELAY.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
