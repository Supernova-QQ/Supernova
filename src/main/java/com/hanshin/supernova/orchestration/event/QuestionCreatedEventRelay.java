package com.hanshin.supernova.orchestration.event;

import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_QUESTION_ID;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_USER_ID;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.STREAM_KEY;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 질문 저장 트랜잭션이 커밋된 뒤 {@link QuestionCreatedEvent} 를 Redis Stream 에 XADD 한다.
 *
 * 커밋 전에 발행하면 컨슈머가 아직 DB 에 없는 질문을 조회해 QUESTION_NOT_FOUND 로 실패할 수 있으므로
 * AFTER_COMMIT 단계에서만 발행한다.
 *
 * 한계: 커밋과 XADD 사이에 서버가 죽거나 XADD 가 실패하면 이벤트는 유실된다. (아웃박스 미적용)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuestionCreatedEventRelay {

    private final StringRedisTemplate stringRedisTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void relayToStream(QuestionCreatedEvent event) {
        try {
            RecordId recordId = stringRedisTemplate.opsForStream().add(
                    StreamRecords.string(Map.of(
                                    FIELD_QUESTION_ID, String.valueOf(event.questionId()),
                                    FIELD_USER_ID, String.valueOf(event.userId())))
                            .withStreamKey(STREAM_KEY));
            log.info("[AI 답변] 이벤트 발행 questionId={}, recordId={}", event.questionId(), recordId);
        } catch (Exception e) {
            // 질문은 이미 커밋되었으므로 예외를 전파하면 성공한 등록 요청이 500 으로 응답된다. 유실 사실만 남긴다.
            log.error("[AI 답변] 이벤트 발행 실패(유실) questionId={}", event.questionId(), e);
        }
    }
}
