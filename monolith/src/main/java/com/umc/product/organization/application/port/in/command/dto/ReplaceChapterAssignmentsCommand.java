package com.umc.product.organization.application.port.in.command.dto;

import java.util.List;

public record ReplaceChapterAssignmentsCommand(String revision, List<ChapterCommand> chapters,
                                              List<Long> deletedChapterIds) {

    public record ChapterCommand(Long chapterId, String temporaryKey, String name, List<Long> schoolIds) {
    }
}
