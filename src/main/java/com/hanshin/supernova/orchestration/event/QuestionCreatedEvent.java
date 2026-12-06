package com.hanshin.supernova.orchestration.event;

/**
 * AI 답변이 요청된 질문이 등록되었음을 알리는 이벤트.
 * 질문 저장 트랜잭션이 커밋된 뒤에만 Redis Stream 으로 전달된다. ({@link QuestionCreatedEventRelay})
 */
public record QuestionCreatedEvent(Long questionId, Long userId) {
}
