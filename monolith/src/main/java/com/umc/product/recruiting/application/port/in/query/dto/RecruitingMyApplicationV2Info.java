package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingApplicantResult;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

/**
 * 내 지원서 목록 카드 한 건. 공고 정보는 마감 공고 카드와 같은 모양이다.
 */
public record RecruitingMyApplicationV2Info(
    Long applicationId,
    Instant submittedAt,
    RecruitingApplicantResult result,
    RecruitingNoticeStatus noticeStatus,
    RecruitingClosedNoticeV2Info notice
) {

    /**
     * 결과와 공고 칩은 같은 요청 시각으로 계산한다. 학교를 찾지 못했으면 {@code school}이 null이다.
     */
    public static RecruitingMyApplicationV2Info of(
        RecruitingApplication application,
        SchoolDetailInfo school,
        Instant currentTime
    ) {
        return new RecruitingMyApplicationV2Info(
            application.getId(),
            application.getSubmittedAt(),
            RecruitingApplicantResult.of(application.getStatus(), application.getRound(), currentTime),
            RecruitingNoticeStatus.of(application.getRound(), currentTime),
            RecruitingClosedNoticeV2Info.of(application.getRound(), school)
        );
    }
}
