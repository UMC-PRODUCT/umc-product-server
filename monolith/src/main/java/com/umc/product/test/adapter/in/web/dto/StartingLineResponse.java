package com.umc.product.test.adapter.in.web.dto;

import java.util.List;

import com.umc.product.test.application.port.in.command.dto.StartingLineResult;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ChapterLine;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ProjectOutcome;

/**
 * @param applied        이번 호출에 단계를 하나 이상 실행한 프로젝트 수
 * @param unchanged      이미 공개돼 건너뛴 프로젝트 수
 * @param failed         단계가 실패한 프로젝트 수. 다시 부르면 실패한 단계부터 이어서 한다
 * @param failedChapters 지부 단계가 실패한 지부 수. 다시 부르면 그 지부의 남은 단계부터 이어서 한다
 */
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
