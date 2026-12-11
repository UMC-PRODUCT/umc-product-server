package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;

public interface ReplaceRecruitingActivityPartCurriculumUseCase {

    Info replace(Long memberId, Long gisuId, Long roleId, Long partId, ReplaceCurriculumSettingsCommand command);
}
