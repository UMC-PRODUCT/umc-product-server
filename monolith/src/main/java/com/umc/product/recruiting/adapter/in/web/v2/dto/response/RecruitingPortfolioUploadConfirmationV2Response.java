package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "포트폴리오 업로드 완료 결과")
public record RecruitingPortfolioUploadConfirmationV2Response(
    @Schema(description = "등록한 파일 ID. 지원서 제출의 포트폴리오 문항 `fileIds`에 넣습니다")
    String fileId
) {
}
