package com.algosync.backend.domain.review;

import com.algosync.backend.domain.review.dto.ReviewResponseDto;
import com.algosync.backend.domain.review.entity.ReviewEntity;
import com.algosync.backend.domain.submission.dto.SubmissionDto;
import com.algosync.backend.global.exception.ExternalApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 리뷰 제공자를 선택하고 생성된 결과를 제출 ID와 함께 저장합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {
    private final GeminiService geminiService;
    private final NvidiaService nvidiaService;
    private final GroqService groqService;
    private final ReviewJpaRepository reviewJpaRepository;

    ReviewEntity changeEntity(Long submissionId, ReviewResponseDto reviewResponseDto) {
        ReviewEntity reviewEntity = new ReviewEntity();
        reviewEntity.setSubmissionId(submissionId);
        reviewEntity.setTimeComplexity(reviewResponseDto.getTimeComplexity());
        reviewEntity.setSpaceComplexity(reviewResponseDto.getSpaceComplexity());
        reviewEntity.setFeedback(reviewResponseDto.getFeedback());
        reviewEntity.setScore(Integer.parseInt(reviewResponseDto.getScore()));
        return reviewEntity;
    }

    public ReviewResponseDto requestReview(Long submissionId, SubmissionDto dto, String prevCode) {
        ReviewResponseDto review;
        try {
            review = geminiService.requestReview(dto, prevCode);
        } catch (ExternalApiException e) {
            switch (e.getCode()) {
                case "GEMINI_SERVICE_UNAVAILABLE", "GEMINI_EMPTY_RESPONSE", "GEMINI_INVALID_RESPONSE" -> {
                    log.warn("Gemini review failed ({}). Falling back to NVIDIA.", e.getCode());
                    review = requestFallback(dto, prevCode);
                }
                default -> throw e;
            }
        }
        reviewJpaRepository.save(changeEntity(submissionId, review));
        return review;
    }

    private ReviewResponseDto requestFallback(SubmissionDto dto, String prevCode) {
        try {
            return nvidiaService.requestReview(dto, prevCode);
        } catch (ExternalApiException failure) {
            if (!groqService.isConfigured()) {
                throw failure;
            }
            log.warn("NVIDIA review failed ({}). Falling back to Groq.", failure.getCode());
            return groqService.requestReview(dto, prevCode);
        }
    }
}
