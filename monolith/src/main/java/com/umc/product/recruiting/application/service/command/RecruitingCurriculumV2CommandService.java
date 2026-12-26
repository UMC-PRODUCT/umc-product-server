package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.ReplaceCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingCurriculumV2UseCase;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingCurriculumV2CommandService implements ReplaceRecruitingCurriculumV2UseCase {

    private final RecruitingSettingsRoleSelection roleSelection;
    private final GetGisuUseCase gisus;
    private final ReplaceCurriculumSettingsUseCase curriculums;

    @Override
    public PartInfo replace(Long memberId, Long gisuId,
                            Long challengerRoleId, ChallengerPart part, ReplaceCurriculumSettingsCommand command) {
        var role = roleSelection.requireForWrite(memberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralMember());
        gisus.getById(gisuId);
        return curriculums.replace(gisuId, part, command);
    }
}
