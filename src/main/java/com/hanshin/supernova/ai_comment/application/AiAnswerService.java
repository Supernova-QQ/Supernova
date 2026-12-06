package com.hanshin.supernova.ai_comment.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.hanshin.supernova.ai_comment.dto.response.AiAnswerResponse;
import com.hanshin.supernova.ai_comment.util.ChatGptAPIManager;
import com.hanshin.supernova.auth.model.AuthUser;
import com.hanshin.supernova.exception.dto.ErrorType;
import com.hanshin.supernova.exception.gpt.GptInvalidException;
import com.hanshin.supernova.rate_limiter.annotation.RateLimit;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.json.simple.parser.ParseException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;

@Service
@RequiredArgsConstructor
public class AiAnswerService {

    private final ChatGptAPIManager chatGptAPIManager;

    /**
     * AI 답변 생성 한도(사용자당 하루 5회)를 1회 차감한다. 토큰 차감은 RateLimitingAspect 가 수행하며,
     * 한도를 넘으면 RateLimitExceededException(429)이 발생한다.
     * AI 답변은 비동기 컨슈머에서 생성되므로, 사용자가 결과를 알 수 있도록 요청 처리(동기) 구간에서 호출한다.
     */
    @RateLimit(key = "'createAIAnswerTest:user' + #user.id", limit = 5, period = 24 * 60 * 60)
    public void consumeAiAnswerQuota(AuthUser user) {
    }

    /**
     * 처리율 제한은 호출 측에서 {@link #consumeAiAnswerQuota(AuthUser)} 로 미리 확인한다.
     */
    public AiAnswerResponse generateAiAnswer(String title, String content) {

        try {
            return chatGptAPIManager.generateAiAnswer(title, content);
        } catch (ParseException | JsonProcessingException e) {
            throw new GptInvalidException(ErrorType.JSON_PARSE_EXCEPTION);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401) {
                throw new GptInvalidException(ErrorType.GPT_UNAUTHORIZED);
            } else if (e.getStatusCode().value() == 429) {
                throw new GptInvalidException(ErrorType.GPT_RATE_LIMIT_EXCEEDED);
            } else {
                throw new GptInvalidException(ErrorType.GPT_REQUEST_FAILED);
            }
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    @RateLimit(key = "'createAIAnswerTest:user' + #user.id", limit = 5, period = 24 * 60 * 60)
    public AiAnswerResponse regenerateAiAnswer(AuthUser user, String title, String content, String preAnswer) {
        try {
            return chatGptAPIManager.regenerateAiAnswer(title, content, preAnswer);
        } catch (ParseException | JsonProcessingException e) {
            throw new GptInvalidException(ErrorType.JSON_PARSE_EXCEPTION);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401) {
                throw new GptInvalidException(ErrorType.GPT_UNAUTHORIZED);
            } else if (e.getStatusCode().value() == 429) {
                throw new GptInvalidException(ErrorType.GPT_RATE_LIMIT_EXCEEDED);
            } else {
                throw new GptInvalidException(ErrorType.GPT_REQUEST_FAILED);
            }
        }
    }
}