package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingApplicantResult;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

/**
 * 내 지원서 하나와 지원한 공고 본문. 공고 값은 지금 회차 값이다.
 * 지원 파트는 1지망이고, 합격 파트는 주지 않는다(v2는 합격 파트가 지원 파트와 같다).
 */
public record RecruitingAppliedNoticeV2Info(
    Long applicationId,
    ChallengerTrack appliedTrack,
    Instant submittedAt,
    RecruitingApplicantResult result,
    RecruitingNoticeStatus noticeStatus,
    RecruitingNoticeV2Info notice
) {

    /**
     * 결과와 공고 칩은 같은 요청 시각으로 계산한다. 학교를 찾지 못했으면 {@code school}이 null이다.
     */
    public static RecruitingAppliedNoticeV2Info of(
        RecruitingApplication application,
        SchoolDetailInfo school,
        Instant currentTime
    ) {
        return new RecruitingAppliedNoticeV2Info(
            application.getId(),
            application.getFirstChoice(),
            application.getSubmittedAt(),
            RecruitingApplicantResult.of(application.getStatus(), application.getRound(), currentTime),
            RecruitingNoticeStatus.of(application.getRound(), currentTime),
            RecruitingNoticeV2Info.of(application.getRound(), school)
        );
    }
}
