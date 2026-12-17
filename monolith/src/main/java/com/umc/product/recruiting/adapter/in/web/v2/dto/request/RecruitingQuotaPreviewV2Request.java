package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "자동 배정안 계산 요청")
public record RecruitingQuotaPreviewV2Request(
    @Schema(description = "특정 지부만 계산하려면 지부 ID 지정. null이면 전체 지부 계산")
    Long chapterId
) {}
