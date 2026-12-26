package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticesV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 마감된 모집 공고 목록")
public record RecruitingClosedNoticesV2Response(
    @Schema(description = "오늘 날짜의 기수. 기수 사이 공백기면 null", nullable = true)
    Long generation,
    @Schema(description = "마감된 공고. 정규 모집 → 추가 모집 1차 → 2차 순. 없으면 빈 배열")
    List<RecruitingNoticeCardV2Response> notices
) {
    public static RecruitingClosedNoticesV2Response from(RecruitingClosedNoticesV2Info info) {
        return new RecruitingClosedNoticesV2Response(
            info.generation(),
            info.notices().stream().map(RecruitingNoticeCardV2Response::from).toList()
        );
    }
}
