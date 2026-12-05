package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;

public interface ReplaceRecruitingCurriculumV2UseCase {

    PartInfo replace(Long memberId, Long gisuId,
                     Long challengerRoleId, ChallengerPart part, ReplaceCurriculumSettingsCommand command);
}
