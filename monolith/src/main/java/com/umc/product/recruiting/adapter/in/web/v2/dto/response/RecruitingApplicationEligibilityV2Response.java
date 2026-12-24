package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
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
    @Schema(description = REASONS_DESCRIPTION)
    List<RecruitingIneligibleReason> reasons,
    @Schema(
        description = "응답을 만든 서버 시각(UTC, ms). 기기 시계와의 차이를 구해 서류 접수 종료 시각에 제출 버튼을 닫고, "
            + "제출 요청의 clientRequestedAt을 계산하는 데 씁니다",
        example = "2026-12-15T14:59:30.123Z"
    )
    Instant serverTime
) {

    /**
     * 사유마다 제출 때 나는 오류 코드는 {@link RecruitingIneligibleReason#getErrorCode()}와 같아야 한다.
     */
    static final String REASONS_DESCRIPTION = """
        지원할 수 없는 사유를 판정 순서대로 모두 담습니다.

        - 지원할 수 있으면 빈 배열입니다.
        - 제출하면 첫 사유의 오류 코드로 거절합니다(공통 오류 응답, 409).
        - 이 조회는 서류 접수 종료 시각에 바로 `APPLICATION_CLOSED`를 줍니다. 제출만 종료 뒤 유예 시간(기본 30초)까지 도착한 요청을 받습니다.

        | 순서 | 사유 | 뜻 | 제출 오류 코드 | 오류 메시지 |
        |---|---|---|---|---|
        | 1 | `NOT_MY_SCHOOL` | 내 학교 공고 아님 | `RECRUITING-0331` | 내 학교의 모집 공고에만 지원할 수 있어요. |
        | 2 | `ALREADY_APPLIED` | 이 공고에 지원서 있음 | `RECRUITING-0301` | 이미 같은 모집 차수에 제출한 지원서가 있어요. |
        | 3 | `APPLICATION_CLOSED` | 접수 기간 아님 | `RECRUITING-0332` | 모집이 마감되어 지원할 수 없어요. |
        | 4 | `ACTIVE_IN_OTHER_SCHOOL` | 같은 기수 다른 학교에 제출한 지원서 | `RECRUITING-0302` \
        | 같은 기수의 다른 학교 모집에 이미 지원했어요. |
        | 5 | `ACTIVE_IN_GISU` | 같은 기수 다른 회차에 제출한 지원서(결과와 상관없음) | `RECRUITING-0303` \
        | 같은 기수에 이미 지원했어요. 한 기수에는 한 번만 지원할 수 있어요. |
        """;

    public static RecruitingApplicationEligibilityV2Response from(
        RecruitingApplicationEligibilityInfo info,
        Instant serverTime
    ) {
        return new RecruitingApplicationEligibilityV2Response(
            info.applicationState(),
            info.canApply(),
            info.applicationId(),
            info.reasons(),
            serverTime
        );
    }
}
