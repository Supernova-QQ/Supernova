package com.hanshin.supernova.orchestration.application;

import com.hanshin.supernova.answer.application.AiCommentService;
import com.hanshin.supernova.news.application.NewsService;
import com.hanshin.supernova.question.domain.Question;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 생성된 AI 답변으로 AI 댓글과 알림을 한 트랜잭션에서 저장한다.
 * GPT 호출(수 초)을 트랜잭션 밖에 두기 위해 별도 빈으로 분리했다. (같은 클래스 내부 호출은 프록시가 적용되지 않음)
 */
@Component
@RequiredArgsConstructor
public class AiAnswerResultWriter {

    private final AiCommentService aiCommentService;
    private final NewsService newsService;

    @Transactional
    public void save(Question question, String aiAnswer) {
        aiCommentService.createAiComment(
                QuestionOrchestrator.buildAiCommentRequest(question.getId(), aiAnswer));
        newsService.createNews(QuestionOrchestrator.buildNewsRequest(question));
    }
}
