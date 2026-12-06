package com.hanshin.supernova.support;

import com.hanshin.supernova.ai_comment.util.ChatGptAPIManager;
import com.hanshin.supernova.answer.application.AiCommentService;
import com.hanshin.supernova.orchestration.application.AiAnswerEventHandler;
import java.time.Duration;
import java.util.function.BooleanSupplier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 통합 테스트 공통 설정.
 * Redis Stream(XADD, Consumer Group)은 Redis 5 이상이 필요하므로 Testcontainers 로 redis:7 을 띄운다.
 * 컨테이너는 JVM 당 한 번만 시작해 여러 테스트 클래스가 공유한다.
 *
 * Mock/Spy 빈과 @Import 를 여기에만 선언해 모든 통합 테스트가 같은 스프링 컨텍스트를 쓰게 한다.
 * 컨텍스트가 여러 개면 각 컨텍스트의 Stream 컨슈머가 같은 Consumer Group 메시지를 나눠 가져가
 * 테스트가 다른 컨텍스트(실제 GPT 호출)에서 처리되는 일이 생긴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(QuestionTestFixture.class)
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    protected static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @MockBean
    protected ChatGptAPIManager chatGptAPIManager;
    @SpyBean
    protected AiCommentService aiCommentService;
    @SpyBean
    protected AiAnswerEventHandler aiAnswerEventHandler;

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    protected static boolean waitUntil(BooleanSupplier condition, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }
}
