package com.umc.product.organization.application.port.in.command;

import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;

public interface ReplaceChapterAssignmentsUseCase {

    ChapterAssignmentsInfo replace(Long gisuId, ReplaceChapterAssignmentsCommand command);
}
