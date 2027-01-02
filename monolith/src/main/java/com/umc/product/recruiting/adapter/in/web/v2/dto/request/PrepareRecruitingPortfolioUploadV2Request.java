package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Pattern.Flag;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PrepareRecruitingPortfolioUploadV2Request(
    @Schema(description = "지원할 공고 ID(회차 ID)") @NotNull @Positive Long noticeId,
    @Schema(description = "확장자를 포함한 파일 이름(255자 이하). PDF만 받습니다", example = "포트폴리오.pdf")
    @NotBlank @Size(max = 255) String fileName,
    @Schema(description = "파일 MIME 타입", example = "application/pdf")
    @NotBlank @Pattern(regexp = "application/pdf", flags = Flag.CASE_INSENSITIVE) String contentType,
    @Schema(description = "파일 크기(바이트). 200MB(209715200) 이하", example = "1048576") @NotNull @Positive Long fileSize
) {
}
