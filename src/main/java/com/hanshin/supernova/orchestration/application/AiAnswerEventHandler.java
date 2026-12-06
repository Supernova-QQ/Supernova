package com.hanshin.supernova.orchestration.application;

import com.hanshin.supernova.ai_comment.application.AiAnswerService;
import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.answer.infrastructure.AiCommentRepository;
import com.hanshin.supernova.auth.model.AuthUserImpl;
import com.hanshin.supernova.question.domain.Question;
import com.hanshin.supernova.validation.QuestionValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Redis Stream 으로 전달된 질문 등록 이벤트를 처리한다.
 * AI 답변 생성(GPT) → AI 댓글 저장 → 알림 생성
 *
 * 멱등성: 같은 메시지가 다시 전달돼도 AI 댓글·알림은 한 번만 생긴다.
 * 1) 처리 전에 AI 댓글 존재 여부를 확인해 이미 처리된 질문은 GPT 호출 없이 건너뛴다.
 * 2) 동시에 처리되는 경우는 ai_comment.question_id 유니크 제약이 막고, 위반 시 이미 처리된 것으로 본다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiAnswerEventHandler {

    private final QuestionValidator questionValidator;
    private final AiAnswerService aiAnswerService;
    private final AiAnswerResultWriter aiAnswerResultWriter;
    private final AiCommentRepository aiCommentRepository;

    public void handle(Long questionId, Long userId) {
        if (aiCommentRepository.existsByQuestionId(questionId)) {
            log.info("[AI 답변] 이미 처리된 질문, 건너뜀 questionId={}", questionId);
            return;
        }

        Question question = questionValidator.getQuestionOrThrowIfNotExist(questionId);

        AiAnswerResponse aiAnswer = aiAnswerService.generateAiAnswer(
                new AuthUserImpl(userId, null, null, null),
                question.getTitle(), question.getContent());

        try {
            aiAnswerResultWriter.save(question, aiAnswer.getAnswer());
        } catch (DataIntegrityViolationException e) {
            if (!aiCommentRepository.existsByQuestionId(questionId)) {
                throw e;
            }
            log.info("[AI 답변] 동시에 처리된 중복 메시지, 저장 생략 questionId={}", questionId);
            return;
        }
        log.info("[AI 답변] 처리 완료 questionId={}", questionId);
    }
}
