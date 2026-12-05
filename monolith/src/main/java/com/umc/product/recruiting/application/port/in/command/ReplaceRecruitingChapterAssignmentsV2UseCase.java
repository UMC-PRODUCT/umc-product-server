package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;

public interface ReplaceRecruitingChapterAssignmentsV2UseCase {

    ChapterAssignmentsInfo replace(Long memberId, Long gisuId,
                                   Long challengerRoleId, ReplaceChapterAssignmentsCommand command);
}
