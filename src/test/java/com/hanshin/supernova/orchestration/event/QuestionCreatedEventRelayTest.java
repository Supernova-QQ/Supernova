package com.hanshin.supernova.orchestration.event;

import static com.hanshin.supernova.orchestration.event.AiAnswerStream.STREAM_KEY;
import static org.assertj.core.api.Assertions.assertThat;

import com.hanshin.supernova.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class QuestionCreatedEventRelayTest extends IntegrationTestSupport {

    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("이벤트는 트랜잭션 커밋 후에만 Stream 에 추가된다")
    void publishedOnlyAfterCommit() {
        long before = streamSize();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            eventPublisher.publishEvent(new QuestionCreatedEvent(-1L, -1L));
            assertThat(streamSize()).as("커밋 전").isEqualTo(before);
        });

        assertThat(streamSize()).as("커밋 후").isEqualTo(before + 1);
    }

    @Test
    @DisplayName("트랜잭션이 롤백되면 이벤트는 Stream 에 추가되지 않는다")
    void notPublishedOnRollback() {
        long before = streamSize();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            eventPublisher.publishEvent(new QuestionCreatedEvent(-1L, -1L));
            status.setRollbackOnly();
        });

        assertThat(streamSize()).isEqualTo(before);
    }

    private long streamSize() {
        Long size = redisTemplate.opsForStream().size(STREAM_KEY);
        return size == null ? 0 : size;
    }
}
