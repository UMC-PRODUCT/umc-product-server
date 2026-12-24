package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingMyApplicationV2Info;
import com.umc.product.recruiting.domain.RecruitingApplicantResult;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 내 지원서 목록")
public record RecruitingMyApplicationsV2Response(
    @Schema(description = "제출한 지원서. 제출 최신순(같으면 지원서 ID 큰 것 먼저). 없으면 빈 배열")
    List<Application> applications
) {
    public static RecruitingMyApplicationsV2Response from(List<RecruitingMyApplicationV2Info> infos) {
        return new RecruitingMyApplicationsV2Response(infos.stream().map(Application::from).toList());
    }

    @Schema(name = "RecruitingMyApplicationV2Card", description = "내 지원서 카드")
    public record Application(
        Long applicationId,
        @Schema(description = "제출 시각. 제출 시각이 없는 옛 지원서만 null이고 목록 맨 뒤", nullable = true)
        Instant submittedAt,
        @Schema(description = "지원 결과. PENDING(발표 전) · DOCUMENT_PASSED(서류합격) · ACCEPTED(합격) · REJECTED(불합격). "
            + "서류를 통과하면 서류 발표 시각부터 DOCUMENT_PASSED이고, 최종 판정은 최종 발표 시각부터 보입니다. "
            + "결과 값은 늘어날 수 있으니 모르는 값은 PENDING(발표 전)처럼 보여 주세요")
        RecruitingApplicantResult result,
        @Schema(description = "공고 칩. 운영진이 닫았거나 서류 접수 종료 시각이 지났으면 CLOSED")
        RecruitingNoticeStatus noticeStatus,
        @Schema(description = "지원한 공고. 공고 목록 카드(RecruitingNoticeCardV2Response)와 같은 모양이고 값은 지금 회차 값")
        RecruitingNoticeCardV2Response notice
    ) {
        static Application from(RecruitingMyApplicationV2Info info) {
            return new Application(
                info.applicationId(),
                info.submittedAt(),
                info.result(),
                info.noticeStatus(),
                RecruitingNoticeCardV2Response.from(info.notice())
            );
        }
    }
}
