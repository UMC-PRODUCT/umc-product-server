package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.curriculum.application.port.in.command.ReplaceCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingActivityPartCurriculumCommandService implements ReplaceRecruitingActivityPartCurriculumUseCase {

    private final RecruitingActivityPartAccess access;
    private final ReplaceCurriculumSettingsUseCase curriculums;

    @Override
    public Info replace(Long memberId, Long gisuId, Long roleId, Long partId, ReplaceCurriculumSettingsCommand command) {
        var part = access.require(memberId, gisuId, roleId, partId);
        return new Info(part, curriculums.replaceActivityPart(gisuId, partId, command));
    }
}
