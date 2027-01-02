package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ActivityPartCurriculumDraftInfo(String revision, Instant updatedAt, List<CurriculumInfo> curriculums) {

    private static final String WITHOUT_NUL = "[^\\x00]*";

    public static ActivityPartCurriculumDraftInfo empty() {
        return new ActivityPartCurriculumDraftInfo("0", null, List.of());
    }

    public record CurriculumInfo(UUID curriculumId, @Pattern(regexp = WITHOUT_NUL) String title,
                                 @NotNull List<@NotNull @Valid WorkbookInfo> workbooks) {
    }

    public record WorkbookInfo(UUID workbookId, @Pattern(regexp = WITHOUT_NUL) String title,
                               @NotNull List<@NotNull @Valid MissionInfo> missions) {
    }

    public record MissionInfo(UUID missionId, @Pattern(regexp = WITHOUT_NUL) String title) {
    }
}
