package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingRound;

/**
 * 마감된 공고 목록 카드 한 건입니다. 공고 ID는 회차 ID를 씁니다.
 */
public record RecruitingClosedNoticeV2Info(
    Long noticeId,
    String title,
    String schoolName,
    String schoolLogoImageUrl,
    List<ChallengerTrack> recruitableTracks,
    Instant documentStartAt,
    Instant documentEndAt
) {
    public static RecruitingClosedNoticeV2Info of(RecruitingRound round, SchoolDetailInfo school) {
        return new RecruitingClosedNoticeV2Info(
            round.getId(),
            round.getTitle(),
            school.schoolName(),
            school.logoImageUrl(),
            RecruitingNoticeV2Info.sortedTracks(round.getRecruitableTracks()),
            round.getDocumentStartAt(),
            round.getDocumentEndAt()
        );
    }
}
