package com.algosync.backend.domain.review;

import com.algosync.backend.domain.review.dto.ReviewResponseDto;
import com.algosync.backend.domain.submission.dto.SubmissionDto;
import com.algosync.backend.global.exception.ExternalApiException;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class GroqService {
    private final ObjectMapper objectMapper;
    private final ReviewPromptFactory promptFactory;

    @Value("${groq.api.key}")
    private String apiKey;

    @Value("${groq.api.model}")
    private String modelName;

    @Value("${groq.api.url}")
    private String baseUrl;

    boolean isConfigured() {
        return !apiKey.isBlank()
                && !baseUrl.isBlank()
                && !modelName.isBlank();
    }

    public ReviewResponseDto requestReview(SubmissionDto dto, String prevCode) {
        try {
            log.info("그록 api 사용");
            var model = OpenAiChatModel.builder()
                    .apiKey(apiKey)
                    .baseUrl(baseUrl)
                    .modelName(modelName)
                    .responseFormat("json_object")
                    .timeout(Duration.ofSeconds(15))
                    .maxRetries(0)
                    .build();
            String response = model.chat(promptFactory.createPrompt(dto, prevCode));
            ReviewResponseDto review = objectMapper.readValue(response, ReviewResponseDto.class);
            if (!ReviewResponseDto.isValid(review)) {
                throw new IllegalArgumentException("Invalid Groq review response");
            }
            log.info("그록 api 리뷰 완료");
            return review;
        } catch (Exception failure) {
            log.error("Groq review request failed", failure);
            throw ExternalApiException.groqReviewFailed(failure);
        }
    }
}
