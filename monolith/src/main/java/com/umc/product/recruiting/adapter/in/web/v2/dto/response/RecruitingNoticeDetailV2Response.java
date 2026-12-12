package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 모집 공고 본문")
public record RecruitingNoticeDetailV2Response(
    @Schema(description = "공고 ID. 회차 ID와 같습니다")
    Long noticeId,
    String title,
    @Schema(description = "학교 이름. 학교 행이 없으면 null(공고 조회에서는 늘 있음)", nullable = true)
    String schoolName,
    @Schema(description = "학교 로고 이미지 주소. 등록되지 않았으면 null", nullable = true)
    String schoolLogoImageUrl,
    @Schema(description = "모집 파트")
    List<ChallengerTrack> recruitableTracks,
    @Schema(description = "공고 작성 일자")
    Instant createdAt,
    @Schema(description = "공고 본문", nullable = true)
    String announcement,
    Instant documentStartAt,
    Instant documentEndAt,
    Instant documentResultPublishedAt,
    @Schema(description = "면접 시작. 면접이 없는 회차면 null", nullable = true)
    Instant interviewStartAt,
    @Schema(description = "면접 종료. 면접이 없는 회차면 null", nullable = true)
    Instant interviewEndAt,
    Instant finalResultPublishedAt
) {
    public static RecruitingNoticeDetailV2Response from(RecruitingNoticeV2Info info) {
        return new RecruitingNoticeDetailV2Response(
            info.noticeId(),
            info.title(),
            info.schoolName(),
            info.schoolLogoImageUrl(),
            info.recruitableTracks(),
            info.createdAt(),
            info.announcement(),
            info.documentStartAt(),
            info.documentEndAt(),
            info.documentResultPublishedAt(),
            info.interviewStartAt(),
            info.interviewEndAt(),
            info.finalResultPublishedAt()
        );
    }
}
