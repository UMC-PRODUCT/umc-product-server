package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingPublicNoticesV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 비로그인 모집 공고 목록 한 페이지")
public record RecruitingPublicNoticesV2Response(
    @Schema(description = "오늘 날짜의 기수. 기수 사이 공백기면 null", nullable = true)
    Long generation,
    @Schema(description = "이 페이지의 공고 카드(최대 6개). 없으면 빈 배열")
    List<RecruitingClosedNoticesV2Response.Notice> notices,
    @Schema(description = "실제로 돌려준 페이지(1부터). 요청 페이지가 범위를 넘으면 가장 가까운 페이지(1 또는 마지막)", example = "1")
    int page,
    @Schema(description = "전체 페이지 수. 공고가 없으면 0", example = "3")
    int totalPages
) {

    public static RecruitingPublicNoticesV2Response from(RecruitingPublicNoticesV2Info info) {
        return new RecruitingPublicNoticesV2Response(
            info.generation(),
            info.notices().stream().map(RecruitingClosedNoticesV2Response.Notice::from).toList(),
            info.page(),
            info.totalPages()
        );
    }
}
