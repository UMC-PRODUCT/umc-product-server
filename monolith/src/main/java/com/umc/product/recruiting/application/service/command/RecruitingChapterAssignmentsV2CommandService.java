package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ReplaceChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingChapterAssignmentsV2UseCase;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingChapterAssignmentsV2CommandService implements ReplaceRecruitingChapterAssignmentsV2UseCase {

    private final RecruitingSettingsRoleSelection roleSelection;
    private final ReplaceChapterAssignmentsUseCase assignments;

    @Override
    public ChapterAssignmentsInfo replace(Long memberId, Long gisuId,
                                          Long challengerRoleId, ReplaceChapterAssignmentsCommand command) {
        var role = roleSelection.requireForWrite(memberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralMember());
        return assignments.replace(gisuId, command);
    }
}
