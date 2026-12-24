package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.CurriculumInfo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReplaceActivityPartCurriculumRequest(
    @NotBlank String revision, @NotNull List<@Valid @NotNull CurriculumInfo> curriculums
) {
}
