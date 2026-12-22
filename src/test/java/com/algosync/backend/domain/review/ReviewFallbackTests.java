package com.algosync.backend.domain.review;

import com.algosync.backend.domain.review.dto.ReviewResponseDto;
import com.algosync.backend.domain.review.entity.ReviewEntity;
import com.algosync.backend.domain.submission.dto.SubmissionDto;
import com.algosync.backend.global.exception.ExternalApiException;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

import java.net.SocketTimeoutException;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReviewFallbackTests {
    private static final String PROMPT = "Review this submission";
    private static final String VALID_REVIEW = """
            {"timeComplexity":"O(n)","spaceComplexity":"O(1)","feedback":"반복문을 한 번 실행합니다.","score":"80"}
            """;

    private final SubmissionDto submission = mock(SubmissionDto.class);
    private final GoogleAiGeminiChatModel geminiModel = mock(GoogleAiGeminiChatModel.class);
    private final NvidiaService nvidiaService = mock(NvidiaService.class);
    private final GroqService groqService = mock(GroqService.class);
    private final ReviewJpaRepository repository = mock(ReviewJpaRepository.class);
    private final ReviewPromptFactory promptFactory = mock(ReviewPromptFactory.class);
    private final ReviewService reviewService = new ReviewService(
            new GeminiService(new ObjectMapper(), promptFactory), nvidiaService, groqService, repository);

    @ParameterizedTest
    @MethodSource("fallbackErrors")
    void callsNvidiaForTransientGeminiErrors(RuntimeException error) {
        when(geminiModel.chat(PROMPT)).thenThrow(error);
        assertNvidiaReviewIsSaved();
    }

    static Stream<RuntimeException> fallbackErrors() {
        return Stream.of(
                new HttpException(429, "Quota exceeded"),
                new RateLimitException("Quota exceeded"),
                new HttpException(503, "Service unavailable"),
                new RuntimeException(new SocketTimeoutException("Read timed out")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "{", "null", "{}", "{\"score\":\"101\"}"})
    void callsNvidiaForInvalidGeminiResponses(String response) {
        when(geminiModel.chat(PROMPT)).thenReturn(response);
        assertNvidiaReviewIsSaved();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403})
    void propagatesRequestAndAuthErrors(int status) {
        when(geminiModel.chat(PROMPT)).thenThrow(new HttpException(status, "Request failed"));
        ExternalApiException error = assertThrows(ExternalApiException.class, this::requestReview);
        assertEquals("GEMINI_REVIEW_FAILED", error.getCode());
        verifyNoInteractions(nvidiaService, groqService, repository);
    }

    @Test
    void savesValidGeminiResponseWithoutCallingNvidia() {
        when(geminiModel.chat(PROMPT)).thenReturn(VALID_REVIEW);
        assertEquals("80", requestReview().getScore());
        verify(repository).save(any(ReviewEntity.class));
        verifyNoInteractions(nvidiaService, groqService);
    }

    @Test
    void propagatesSaveFailureWithoutCallingNvidia() {
        when(geminiModel.chat(PROMPT)).thenReturn(VALID_REVIEW);
        RuntimeException failure = new IllegalStateException("Database unavailable");
        when(repository.save(any(ReviewEntity.class))).thenThrow(failure);
        assertSame(failure, assertThrows(RuntimeException.class, this::requestReview));
        verifyNoInteractions(nvidiaService, groqService);
    }

    @Test
    void savesGroqReviewAfterBothProvidersFail() {
        failFirstTwoProviders();
        when(groqService.isConfigured()).thenReturn(true);
        var fallback = new ReviewResponseDto("O(n)", "O(1)", "피드백", "80");
        when(groqService.requestReview(submission, null)).thenReturn(fallback);
        assertSame(fallback, requestReview());
        verify(repository).save(any(ReviewEntity.class));
    }

    @Test
    void skipsGroqWhenUnconfigured() {
        failFirstTwoProviders();
        assertEquals("NVIDIA_REVIEW_FAILED", assertThrows(ExternalApiException.class, this::requestReview).getCode());
        verify(groqService, org.mockito.Mockito.never()).requestReview(submission, null);
        verifyNoInteractions(repository);
    }

    @Test
    void propagatesFinalFailureWithoutSaving() {
        failFirstTwoProviders();
        when(groqService.isConfigured()).thenReturn(true);
        when(groqService.requestReview(submission, null)).thenThrow(ExternalApiException.groqReviewFailed(null));
        assertEquals("GROQ_REVIEW_FAILED", assertThrows(ExternalApiException.class, this::requestReview).getCode());
        verifyNoInteractions(repository);
    }

    private void failFirstTwoProviders() {
        when(geminiModel.chat(PROMPT)).thenReturn("{}");
        when(nvidiaService.requestReview(submission, null)).thenThrow(ExternalApiException.nvidiaReviewFailed(null));
    }

    private void assertNvidiaReviewIsSaved() {
        ReviewResponseDto fallback = new ReviewResponseDto("O(n)", "O(1)", "반복문을 한 번 실행합니다.", "80");
        when(nvidiaService.requestReview(submission, null)).thenReturn(fallback);
        assertSame(fallback, requestReview());
        verify(nvidiaService).requestReview(submission, null);
        verifyNoInteractions(groqService);
        verify(repository).save(any(ReviewEntity.class));
    }

    private ReviewResponseDto requestReview() {
        when(promptFactory.createPrompt(submission, null)).thenReturn(PROMPT);
        var builder = mock(GoogleAiGeminiChatModel.builder().getClass(), RETURNS_SELF);
        try (var modelFactory = mockStatic(GoogleAiGeminiChatModel.class)) {
            modelFactory.when(GoogleAiGeminiChatModel::builder).thenReturn(builder);
            when(builder.build()).thenReturn(geminiModel);
            return reviewService.requestReview(1L, submission, null);
        }
    }
}
