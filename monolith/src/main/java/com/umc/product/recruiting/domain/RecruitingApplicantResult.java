package com.umc.product.recruiting.domain;

import java.time.Instant;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

/**
 * 지원자에게 보이는 지원 결과. 운영진 판정은 그 판정의 발표 시각 전까지 숨긴다.
 * <p>
 * 서류를 통과한 지원서(면접 단계, 최종 판정)는 서류 발표부터 {@code DOCUMENT_PASSED}다.
 * 최종 판정은 최종 발표 전까지 서류합격으로만 보인다.
 */
public enum RecruitingApplicantResult {
    PENDING,
    DOCUMENT_PASSED,
    ACCEPTED,
    REJECTED;

    /**
     * 판정이 없는 제출 상태는 발표 전으로 본다.
     * 작성 중·철회 지원서는 지원자 화면에 나오지 않으므로 결과를 계산하지 않는다. 부르는 쪽이 미리 거른다.
     */
    public static RecruitingApplicantResult of(
        RecruitingApplicationStatus status,
        RecruitingRound round,
        Instant currentTime
    ) {
        return switch (status) {
            case SUBMITTED -> PENDING;
            case DOCUMENT_FAILED -> round.isDocumentResultPublishedAt(currentTime) ? REJECTED : PENDING;
            case INTERVIEW_ASSIGNED, INTERVIEW_SKIPPED -> documentPassedOrPending(round, currentTime);
            case FINAL_FAILED -> round.isFinalResultPublishedAt(currentTime)
                ? REJECTED
                : documentPassedOrPending(round, currentTime);
            case FINAL_PASSED -> round.isFinalResultPublishedAt(currentTime)
                ? ACCEPTED
                : documentPassedOrPending(round, currentTime);
            case DRAFT, CANCELLED ->
                throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_TRANSITION);
        };
    }

    private static RecruitingApplicantResult documentPassedOrPending(RecruitingRound round, Instant currentTime) {
        return round.isDocumentResultPublishedAt(currentTime) ? DOCUMENT_PASSED : PENDING;
    }
}
