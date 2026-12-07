package com.umc.product.recruiting.application.port.in.query.dto;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;

public record RecruitingApplicationSubmittedV2Info(
    Long applicationId,
    RecruitingApplicationState applicationState,
    ChallengerTrack appliedTrack
) {

    public static RecruitingApplicationSubmittedV2Info from(RecruitingApplication application) {
        return new RecruitingApplicationSubmittedV2Info(
            application.getId(),
            RecruitingApplicationState.from(application.getStatus()),
            application.getFirstChoice()
        );
    }
}
