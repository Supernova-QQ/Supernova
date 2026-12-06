package com.hanshin.supernova.orchestration.event;

import static com.hanshin.supernova.orchestration.event.AiAnswerStream.CONSUMER_GROUP;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_QUESTION_ID;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.FIELD_USER_ID;

import com.hanshin.supernova.orchestration.application.AiAnswerEventHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

/**
 * Consumer Group 으로 읽은 질문 등록 이벤트를 처리하고, 성공하면 XACK 한다.
 * 실패한 메시지는 ACK 하지 않아 Pending Entries List 에 남는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiAnswerStreamListener implements StreamListener<String, MapRecord<String, String, String>> {

    private final AiAnswerEventHandler aiAnswerEventHandler;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void onMessage(MapRecord<String, String, String> record) {
        Long questionId;
        Long userId;
        try {
            questionId = Long.valueOf(record.getValue().get(FIELD_QUESTION_ID));
            userId = Long.valueOf(record.getValue().get(FIELD_USER_ID));
        } catch (RuntimeException e) {
            // 다시 읽어도 처리할 수 없는 메시지이므로 ACK 하고 버린다.
            log.error("[AI 답변] 잘못된 메시지 recordId={}, value={}", record.getId(), record.getValue());
            acknowledge(record);
            return;
        }

        try {
            aiAnswerEventHandler.handle(questionId, userId);
            acknowledge(record);
        } catch (Exception e) {
            log.error("[AI 답변] 처리 실패(ACK 하지 않음) questionId={}, recordId={}",
                    questionId, record.getId(), e);
        }
    }

    private void acknowledge(MapRecord<String, String, String> record) {
        stringRedisTemplate.opsForStream().acknowledge(CONSUMER_GROUP, record);
    }
}
