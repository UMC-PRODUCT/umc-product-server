package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record ActivityPartCurriculumDraftInfo(String revision, Instant updatedAt, List<CurriculumInfo> curriculums) {

    public static ActivityPartCurriculumDraftInfo empty() {
        return new ActivityPartCurriculumDraftInfo("0", null, List.of());
    }

    public record CurriculumInfo(String curriculumId, String title,
                                 @NotNull List<@NotNull @Valid WorkbookInfo> workbooks) {
    }

    public record WorkbookInfo(String workbookId, String title,
                               @NotNull List<@NotNull @Valid MissionInfo> missions) {
    }

    public record MissionInfo(String missionId, String title) {
    }
}
