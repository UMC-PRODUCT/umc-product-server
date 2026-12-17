package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;

import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand.CurriculumCommand;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReplaceRecruitingCurriculumV2Request(
    @NotBlank String revision, @NotNull @Size(max = 1) List<@NotNull @Valid CurriculumCommand> curriculums
) {

    public ReplaceCurriculumSettingsCommand toCommand() {
        return new ReplaceCurriculumSettingsCommand(revision, curriculums);
    }
}
