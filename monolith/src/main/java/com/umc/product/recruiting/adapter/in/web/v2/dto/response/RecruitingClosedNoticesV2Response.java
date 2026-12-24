package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticesV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeCardV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 마감된 모집 공고 목록")
public record RecruitingClosedNoticesV2Response(
    @Schema(description = "오늘 날짜의 기수. 기수 사이 공백기면 null", nullable = true)
    Long generation,
    @Schema(description = "마감된 공고. 정규 모집 → 추가 모집 1차 → 2차 순. 없으면 빈 배열")
    List<Notice> notices
) {
    public static RecruitingClosedNoticesV2Response from(RecruitingClosedNoticesV2Info info) {
        return new RecruitingClosedNoticesV2Response(
            info.generation(),
            info.notices().stream().map(Notice::from).toList()
        );
    }

    @Schema(description = "공고 목록 카드. 마감 공고, 비로그인 공고 목록, 내 지원서 목록이 같은 모양을 씁니다")
    public record Notice(
        @Schema(description = "공고 ID. 회차 ID와 같습니다")
        Long noticeId,
        String title,
        @Schema(description = "학교 이름. 학교 행이 없으면 null(공고 조회에서는 늘 있음)", nullable = true)
        String schoolName,
        @Schema(description = "학교 로고 이미지 주소. 등록되지 않았으면 null", nullable = true)
        String schoolLogoImageUrl,
        @Schema(description = "모집 파트")
        List<ChallengerTrack> recruitableTracks,
        Instant documentStartAt,
        Instant documentEndAt
    ) {
        public static Notice from(RecruitingNoticeCardV2Info info) {
            return new Notice(
                info.noticeId(),
                info.title(),
                info.schoolName(),
                info.schoolLogoImageUrl(),
                info.recruitableTracks(),
                info.documentStartAt(),
                info.documentEndAt()
            );
        }
    }
}
