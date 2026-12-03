package com.umc.product.curriculum.application.port.in.command.dto.curriculum;

import java.time.Instant;
import java.util.List;

import com.umc.product.curriculum.domain.enums.MissionType;
import com.umc.product.curriculum.domain.enums.OriginalWorkbookType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ReplaceCurriculumSettingsCommand(
    @NotBlank String revision, @NotNull @Size(max = 1) List<@NotNull @Valid CurriculumCommand> curriculums
) {

    public record CurriculumCommand(@Positive Long curriculumId, @NotBlank String title,
                                    @NotNull List<@NotNull @Valid WeekCommand> weeks) {
    }

    public record WeekCommand(@Positive Long weekId, @NotNull @PositiveOrZero Long weekNo,
                              @NotNull Boolean extra, @NotBlank String title, @NotNull Instant startAt,
                              @NotNull Instant endAt, @NotNull List<@NotNull @Valid WorkbookCommand> workbooks) {
    }

    public record WorkbookCommand(@Positive Long workbookId, @NotBlank String title, String description, String url,
                                  String content, OriginalWorkbookType type,
                                  List<@NotNull @Valid MissionCommand> missions) {
    }

    public record MissionCommand(@Positive Long missionId, @NotBlank String title, String description,
                                  MissionType missionType, Boolean necessary) {
    }
}
