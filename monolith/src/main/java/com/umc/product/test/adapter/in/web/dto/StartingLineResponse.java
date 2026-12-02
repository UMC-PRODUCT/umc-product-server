package com.umc.product.test.adapter.in.web.dto;

import java.util.List;

import com.umc.product.test.application.port.in.command.dto.StartingLineResult;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ChapterLine;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ProjectOutcome;

public record StartingLineResponse(
    int applied,
    int unchanged,
    int failed,
    int failedChapters,
    List<ChapterLine> chapters,
    List<ProjectOutcome> projects
) {
    public static StartingLineResponse from(StartingLineResult result) {
        int failed = (int) result.projects().stream().filter(project -> project.failedStep() != null).count();
        int applied = (int) result.projects().stream()
            .filter(project -> project.failedStep() == null && !project.applied().isEmpty()).count();
        int failedChapters = (int) result.chapters().stream().filter(chapter -> chapter.failedStep() != null).count();
        return new StartingLineResponse(applied, result.projects().size() - applied - failed, failed, failedChapters,
            result.chapters(), result.projects());
    }
}
