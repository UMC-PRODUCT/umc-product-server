package com.umc.product.curriculum.application.port.in.command;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;

public interface ReplaceCurriculumSettingsUseCase {

    PartInfo replace(Long gisuId, ChallengerPart part, ReplaceCurriculumSettingsCommand command);
}
