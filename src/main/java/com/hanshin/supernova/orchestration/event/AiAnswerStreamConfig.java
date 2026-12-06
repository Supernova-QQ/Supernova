package com.hanshin.supernova.orchestration.event;

import static com.hanshin.supernova.orchestration.event.AiAnswerStream.CONSUMER_GROUP;
import static com.hanshin.supernova.orchestration.event.AiAnswerStream.STREAM_KEY;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer.StreamMessageListenerContainerOptions;
import org.springframework.data.redis.stream.StreamMessageListenerContainer.StreamReadRequest;

/**
 * stream:question-created 를 Consumer Group(ai-answer-group)으로 구독하는 리스너 컨테이너.
 * Spring Data Redis 3.2 의 컨테이너는 isAutoStartup() 이 false 이므로 직접 start() 한다.
 * 종료 시에는 실행 중인 Lifecycle 빈으로서 컨텍스트가 stop() 을 호출한다.
 */
@Slf4j
@Configuration
public class AiAnswerStreamConfig {

    @Bean
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> aiAnswerStreamContainer(
            RedisConnectionFactory connectionFactory,
            StringRedisTemplate stringRedisTemplate,
            AiAnswerStreamListener listener) {

        createConsumerGroupIfAbsent(stringRedisTemplate);

        StreamMessageListenerContainerOptions<String, MapRecord<String, String, String>> options =
                StreamMessageListenerContainerOptions.builder()
                        .pollTimeout(Duration.ofSeconds(1))
                        .batchSize(10)
                        .errorHandler(e -> log.error("[AI 답변] Stream 읽기 오류", e))
                        .build();

        StreamMessageListenerContainer<String, MapRecord<String, String, String>> container =
                StreamMessageListenerContainer.create(connectionFactory, options);

        container.register(
                StreamReadRequest.builder(StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()))
                        .consumer(Consumer.from(CONSUMER_GROUP, consumerName()))
                        .autoAcknowledge(false)       // 처리 성공 후 리스너에서 직접 XACK
                        .cancelOnError(e -> false)    // 일시적인 읽기 오류로 구독이 끊기지 않도록
                        .build(),
                listener);

        container.start();
        return container;
    }

    /**
     * XGROUP CREATE stream:question-created ai-answer-group 0 MKSTREAM
     * 그룹이 이미 있으면(BUSYGROUP) 무시한다.
     */
    private static void createConsumerGroupIfAbsent(StringRedisTemplate redisTemplate) {
        try {
            redisTemplate.execute(connection -> connection.streamCommands().xGroupCreate(
                    STREAM_KEY.getBytes(StandardCharsets.UTF_8), CONSUMER_GROUP, ReadOffset.from("0"), true),
                    true);
        } catch (RuntimeException e) {
            if (!isBusyGroup(e)) {
                throw e;
            }
        }
    }

    private static boolean isBusyGroup(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains("BUSYGROUP")) {
                return true;
            }
        }
        return false;
    }

    private static String consumerName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "consumer-" + UUID.randomUUID();
        }
    }
}
