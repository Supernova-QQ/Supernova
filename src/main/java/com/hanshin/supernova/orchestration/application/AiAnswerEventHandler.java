package com.hanshin.supernova.orchestration.application;

import com.hanshin.supernova.ai_comment.application.AiAnswerService;
import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.auth.model.AuthUserImpl;
import com.hanshin.supernova.question.domain.Question;
import com.hanshin.supernova.validation.QuestionValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Redis Stream 으로 전달된 질문 등록 이벤트를 처리한다.
 * AI 답변 생성(GPT) → AI 댓글 저장 → 알림 생성
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiAnswerEventHandler {

    private final QuestionValidator questionValidator;
    private final AiAnswerService aiAnswerService;
    private final AiAnswerResultWriter aiAnswerResultWriter;

    public void handle(Long questionId, Long userId) {
        Question question = questionValidator.getQuestionOrThrowIfNotExist(questionId);

        AiAnswerResponse aiAnswer = aiAnswerService.generateAiAnswer(
                new AuthUserImpl(userId, null, null, null),
                question.getTitle(), question.getContent());

        aiAnswerResultWriter.save(question, aiAnswer.getAnswer());
        log.info("[AI 답변] 처리 완료 questionId={}", questionId);
    }
}
