package com.umc.product.curriculum.application.port.in.command;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;

public interface ReplaceCurriculumSettingsUseCase {

    PartInfo replaceActivityPart(Long gisuId, Long partId, ReplaceCurriculumSettingsCommand command);

    PartInfo replace(Long gisuId, ChallengerPart part, ReplaceCurriculumSettingsCommand command);
}
