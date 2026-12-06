package com.umc.product.recruiting.domain;

import java.util.List;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;

/**
 * 지원 가능 여부 판단 결과.
 *
 * @param state            이 공고에 대한 내 지원서 상태(NONE·SUBMITTED)
 * @param applicationId    제출한 지원서 ID. SUBMITTED일 때만 있다
 * @param reasons          지원할 수 없는 사유, 판정 순서대로 모두
 * @param resumableDraftId 이어서 제출할 같은 공고의 본인 작성 중 지원서 ID. 지원자에게 내보내지 않는다
 */
public record RecruitingApplicationEligibility(
    RecruitingApplicationState state,
    Long applicationId,
    List<RecruitingIneligibleReason> reasons,
    Long resumableDraftId
) {

    public RecruitingApplicationEligibility {
        reasons = List.copyOf(reasons);
    }

    public boolean canApply() {
        return reasons.isEmpty();
    }

    /**
     * 사유가 있으면 첫 사유의 오류 코드로 거절한다.
     */
    public void requireApplicable() {
        if (!canApply()) {
            throw new RecruitingDomainException(reasons.getFirst().getErrorCode());
        }
    }
}
