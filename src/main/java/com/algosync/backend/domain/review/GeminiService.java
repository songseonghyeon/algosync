package com.algosync.backend.domain.review;

import com.algosync.backend.domain.review.dto.ReviewResponseDto;
import com.algosync.backend.domain.submission.dto.SubmissionDto;
import com.algosync.backend.global.exception.ExternalApiException;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.InternalServerException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.exception.TimeoutException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.regex.Pattern;

/**
 * Gemini에 코드 리뷰를 요청하고 응답을 리뷰 결과로 변환합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiService {
    private static final Pattern REVIEW_SCORE = Pattern.compile("100|[0-9]{1,2}");

    private final ObjectMapper objectMapper;
    private final ReviewPromptFactory reviewPromptFactory;

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.model}")
    private String modelName;

    // 제출 내용으로 프롬프트를 만들고 Gemini의 응답 JSON을 리뷰 객체로 변환합니다.
    public ReviewResponseDto requestReview(SubmissionDto dto, String prevCode) {
        String prompt = reviewPromptFactory.createPrompt(dto, prevCode);
        try {
            log.info("제미나이 api 사용");
            ReviewResponseDto review = parseReview(buildModel().chat(prompt));
            log.info("제미나이 api 리뷰 완료");
            return review;
        } catch (RuntimeException e) {
            throw classifyReviewFailure(e);
        }
    }

    private ReviewResponseDto parseReview(String response) {
        if (isBlank(response)) {
            throw ExternalApiException.geminiEmptyResponse();
        }

        ReviewResponseDto review = objectMapper.readValue(response, ReviewResponseDto.class);
        if (review == null || isBlank(review.getTimeComplexity()) || isBlank(review.getSpaceComplexity())
                || isBlank(review.getFeedback()) || review.getScore() == null
                || !REVIEW_SCORE.matcher(review.getScore()).matches()) {
            throw ExternalApiException.geminiInvalidResponse(null);
        }
        return review;
    }

    private ExternalApiException classifyReviewFailure(RuntimeException failure) {
        if (failure instanceof ExternalApiException externalFailure) {
            return externalFailure;
        }
        if (failure instanceof JacksonException) {
            return ExternalApiException.geminiInvalidResponse(failure);
        }
        if (isServiceUnavailable(failure)) {
            return ExternalApiException.geminiServiceUnavailable(failure);
        }
        log.error("Gemini review request failed", failure);
        return ExternalApiException.geminiReviewFailed(failure);
    }

    private ChatModel buildModel() {
        return GoogleAiGeminiChatModel.builder()
                .apiKey(apiKey)
                .modelName(modelName)
                .maxRetries(0)
                .build();
    }

    private boolean isServiceUnavailable(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof HttpException httpException) {
                int status = httpException.statusCode();
                return status == 429 || (status >= 500 && status < 600);
            }
            if (current instanceof RateLimitException || current instanceof InternalServerException
                    || current instanceof TimeoutException || current instanceof HttpTimeoutException
                    || current instanceof SocketTimeoutException || current instanceof ConnectException) {
                return true;
            }
        }
        return false;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
