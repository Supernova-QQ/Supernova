package com.hanshin.supernova.orchestration.event;

/**
 * AI 답변 생성용 Redis Stream 키와 필드 이름.
 */
public final class AiAnswerStream {

    public static final String STREAM_KEY = "stream:question-created";
    public static final String CONSUMER_GROUP = "ai-answer-group";

    public static final String FIELD_QUESTION_ID = "questionId";
    public static final String FIELD_USER_ID = "userId";

    private AiAnswerStream() {
    }
}
