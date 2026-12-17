package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingRound;

/**
 * 지원자에게 보여주는 모집 공고 한 건입니다. 공고 ID는 회차 ID를 씁니다.
 */
public record RecruitingNoticeV2Info(
    Long noticeId,
    String title,
    String schoolName,
    String schoolLogoImageUrl,
    List<ChallengerTrack> recruitableTracks,
    Instant createdAt,
    String announcement,
    Instant documentStartAt,
    Instant documentEndAt,
    Instant documentResultPublishedAt,
    Instant interviewStartAt,
    Instant interviewEndAt,
    Instant finalResultPublishedAt
) {
    /**
     * 학교 행이 지워져 학교를 찾지 못하면({@code school == null}) 학교 이름·로고만 비운다. 내 지원서 조회가 쓴다.
     */
    public static RecruitingNoticeV2Info of(RecruitingRound round, SchoolDetailInfo school) {
        return new RecruitingNoticeV2Info(
            round.getId(),
            round.getTitle(),
            school == null ? null : school.schoolName(),
            school == null ? null : school.logoImageUrl(),
            sortedTracks(round.getRecruitableTracks()),
            round.getCreatedAt(),
            round.getAnnouncement(),
            round.getDocumentStartAt(),
            round.getDocumentEndAt(),
            round.getDocumentResultPublishedAt(),
            round.getInterviewStartAt(),
            round.getInterviewEndAt(),
            round.getFinalResultPublishedAt()
        );
    }

    /**
     * 모집 파트를 화면의 칩 순서(PM → Design → Web PE → Mobile PE)로 정렬한다. 운영진이 넣은 순서와 무관하다.
     */
    static List<ChallengerTrack> sortedTracks(List<ChallengerTrack> tracks) {
        return tracks.stream()
            .sorted(Comparator.comparingInt(ChallengerTrack::getSortOrder))
            .toList();
    }
}
