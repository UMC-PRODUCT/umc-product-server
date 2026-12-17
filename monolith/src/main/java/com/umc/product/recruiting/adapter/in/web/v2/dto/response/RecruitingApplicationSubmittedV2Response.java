package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationSubmittedV2Info;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 제출한 지원서")
public record RecruitingApplicationSubmittedV2Response(
    @Schema(description = "지원서 ID")
    Long applicationId,
    @Schema(description = "지원서 상태. 항상 SUBMITTED")
    RecruitingApplicationState applicationState,
    @Schema(description = "지원한 파트")
    ChallengerTrack appliedTrack
) {
    public static RecruitingApplicationSubmittedV2Response from(RecruitingApplicationSubmittedV2Info info) {
        return new RecruitingApplicationSubmittedV2Response(
            info.applicationId(),
            info.applicationState(),
            info.appliedTrack()
        );
    }
}
