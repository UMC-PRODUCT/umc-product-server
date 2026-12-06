package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationEligibilityInfo;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 공고 지원 가능 여부")
public record RecruitingApplicationEligibilityV2Response(
    @Schema(description = "이 공고에 대한 내 지원서 상태. 제출 전이면 NONE, 제출했으면 SUBMITTED")
    RecruitingApplicationState applicationState,
    @Schema(description = "지금 지원할 수 있는지. reasons가 비어 있을 때만 true")
    boolean canApply,
    @Schema(description = "제출한 지원서 ID. applicationState가 SUBMITTED일 때만 있습니다", nullable = true)
    Long applicationId,
    @Schema(description = "지원할 수 없는 사유를 판정 순서대로 모두 담습니다. "
        + "NOT_MY_SCHOOL(내 학교 공고 아님) → APPLICATION_CLOSED(접수 기간 아님) → ALREADY_APPLIED(이 공고에 지원서 있음) "
        + "→ ACTIVE_IN_OTHER_SCHOOL(같은 기수 다른 학교에 진행 중인 지원서) → ACTIVE_IN_GISU(같은 기수에 진행 중인 지원서)")
    List<RecruitingIneligibleReason> reasons
) {
    public static RecruitingApplicationEligibilityV2Response from(RecruitingApplicationEligibilityInfo info) {
        return new RecruitingApplicationEligibilityV2Response(
            info.applicationState(),
            info.canApply(),
            info.applicationId(),
            info.reasons()
        );
    }
}
