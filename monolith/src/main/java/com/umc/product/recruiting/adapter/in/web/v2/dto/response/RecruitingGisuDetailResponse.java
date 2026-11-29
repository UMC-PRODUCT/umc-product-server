package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailInfo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 관리자 기수 상세")
public record RecruitingGisuDetailResponse(
    Long gisuId,
    Long generation,
    Instant startAt,
    Instant endAt,
    boolean active,
    @Schema(description = "요청자가 대상 기수 정보를 편집할 권한이 있는지 여부")
    boolean canEdit,
    @Schema(description = "요청자가 대상 기수를 삭제할 권한이 있는지 여부")
    boolean canDelete
) {
    public static RecruitingGisuDetailResponse from(RecruitingGisuDetailInfo info) {
        return new RecruitingGisuDetailResponse(
            info.gisuId(),
            info.generation(),
            info.startAt(),
            info.endAt(),
            info.active(),
            info.canManage(),
            info.canManage()
        );
    }
}
