package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingOpenNoticeV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 진행 중인 모집 공고")
public record RecruitingOpenNoticeV2Response(
    @Schema(description = "오늘 날짜의 기수. 기수 사이 공백기면 null", nullable = true)
    Long generation,
    @Schema(description = "진행 중인 공고. 없으면 null이고, 화면은 '진행 중인 공고 없음'을 보여줍니다", nullable = true)
    RecruitingNoticeDetailV2Response notice
) {
    public static RecruitingOpenNoticeV2Response from(RecruitingOpenNoticeV2Info info) {
        return new RecruitingOpenNoticeV2Response(
            info.generation(),
            info.notice() == null ? null : RecruitingNoticeDetailV2Response.from(info.notice())
        );
    }
}
