package com.umc.product.curriculum.application.port.in.query;

import java.util.List;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;

public interface GetCurriculumSettingsUseCase {

    List<SummaryInfo> list(Long gisuId);

    DetailInfo getById(Long gisuId, Long curriculumId);

    PartInfo getPart(Long gisuId, ChallengerPart part);

    PartInfo getActivityPart(Long gisuId, Long partId);
}
