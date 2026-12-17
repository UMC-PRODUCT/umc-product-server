package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Pattern.Flag;
import jakarta.validation.constraints.Positive;

public record PrepareSchoolLogoV2Request(
    @NotBlank String fileName,
    @NotBlank @Pattern(regexp = "image/(png|svg\\+xml)", flags = Flag.CASE_INSENSITIVE) String contentType,
    @NotNull @Positive Long fileSize
) {
}
