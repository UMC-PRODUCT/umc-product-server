package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingAppliedNoticeV2Info;
import com.umc.product.recruiting.domain.RecruitingApplicantResult;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 지원한 공고 상세")
public record RecruitingAppliedNoticeV2Response(
    Long applicationId,
    @Schema(description = "지원한 파트(1지망)")
    ChallengerTrack appliedTrack,
    @Schema(description = "제출 시각. 제출 시각이 없는 옛 지원서만 null", nullable = true)
    Instant submittedAt,
    @Schema(description = "지원 결과. PENDING(발표 전) · DOCUMENT_PASSED(서류합격) · ACCEPTED(합격) · REJECTED(불합격). "
        + "서류를 통과하면 서류 발표 시각부터 DOCUMENT_PASSED이고, 최종 판정은 최종 발표 시각부터 보입니다. "
        + "결과 값은 늘어날 수 있으니 모르는 값은 PENDING(발표 전)처럼 보여 주세요")
    RecruitingApplicantResult result,
    @Schema(description = "공고 칩. 운영진이 닫았거나 서류 접수 종료 시각이 지났으면 CLOSED")
    RecruitingNoticeStatus noticeStatus,
    @Schema(description = "지원한 공고 본문. 공고 본문 조회와 같은 모양이고 값은 지금 회차 값")
    RecruitingNoticeDetailV2Response notice
) {
    public static RecruitingAppliedNoticeV2Response from(RecruitingAppliedNoticeV2Info info) {
        return new RecruitingAppliedNoticeV2Response(
            info.applicationId(),
            info.appliedTrack(),
            info.submittedAt(),
            info.result(),
            info.noticeStatus(),
            RecruitingNoticeDetailV2Response.from(info.notice())
        );
    }
}
