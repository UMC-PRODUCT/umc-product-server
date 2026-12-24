package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 관리자 기수 상세")
public record RecruitingGisuDetailV2Response(
    Long gisuId,
    Long generation,
    Instant startAt,
    Instant endAt,
    boolean active,
    Instant recruitingStartAt,
    Instant recruitingEndAt,
    boolean canEditRecruitingStart,
    @Schema(description = "요청자가 대상 기수 정보를 편집할 권한이 있는지 여부")
    boolean canEdit,
    @Schema(description = "요청자가 활동 파트 이름을 편집할 권한이 있는지 여부. 공식 리크루팅 종료 후에는 수정할 수 없습니다.")
    boolean canEditParts,
    @Schema(description = "공식 모집 시작 전에 활동 파트와 연결된 커리큘럼을 삭제할 수 있는지 여부")
    boolean canDeleteParts,
    @Schema(description = "요청자가 대상 기수를 삭제할 권한이 있는지 여부")
    boolean canDelete,
    List<RecruitingActivityPartInfo> parts
) {
    public static RecruitingGisuDetailV2Response from(RecruitingGisuDetailV2Info info) {
        return new RecruitingGisuDetailV2Response(
            info.gisuId(),
            info.generation(),
            info.startAt(),
            info.endAt(),
            info.active(),
            info.recruitingStartAt(),
            info.recruitingEndAt(),
            info.canEditRecruitingStart(),
            info.canEdit(),
            info.canEditParts(),
            info.canDeleteParts(),
            info.canDelete(),
            info.parts()
        );
    }
}
