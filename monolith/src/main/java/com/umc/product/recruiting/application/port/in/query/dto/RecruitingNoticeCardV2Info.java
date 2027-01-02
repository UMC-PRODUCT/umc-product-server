package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingRound;

/**
 * 공고 목록 카드 한 건입니다. 마감 공고 목록, 비로그인 공고 목록, 내 지원서 목록이 같은 카드를 씁니다.
 * 공고 ID는 회차 ID를 씁니다.
 */
public record RecruitingNoticeCardV2Info(
    Long noticeId,
    String title,
    String schoolName,
    String schoolLogoImageUrl,
    List<ChallengerTrack> recruitableTracks,
    Instant documentStartAt,
    Instant documentEndAt
) {
    /**
     * 학교 행이 지워져 학교를 찾지 못하면({@code school == null}) 학교 이름·로고만 비운다. 내 지원서 목록이 쓴다.
     */
    public static RecruitingNoticeCardV2Info of(RecruitingRound round, SchoolDetailInfo school) {
        return new RecruitingNoticeCardV2Info(
            round.getId(),
            round.getTitle(),
            school == null ? null : school.schoolName(),
            school == null ? null : school.logoImageUrl(),
            RecruitingNoticeV2Info.sortedTracks(round.getRecruitableTracks()),
            round.getDocumentStartAt(),
            round.getDocumentEndAt()
        );
    }
}
