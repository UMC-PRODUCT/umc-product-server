package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

import com.umc.product.recruiting.domain.RecruitingApplicationEligibility;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;

public record RecruitingApplicationEligibilityInfo(
    RecruitingApplicationState applicationState,
    boolean canApply,
    Long applicationId,
    List<RecruitingIneligibleReason> reasons
) {

    public static RecruitingApplicationEligibilityInfo from(RecruitingApplicationEligibility eligibility) {
        return new RecruitingApplicationEligibilityInfo(
            eligibility.state(),
            eligibility.canApply(),
            eligibility.applicationId(),
            eligibility.reasons()
        );
    }
}
