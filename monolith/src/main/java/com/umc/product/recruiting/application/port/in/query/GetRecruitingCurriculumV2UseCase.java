package com.umc.product.recruiting.application.port.in.query;

import java.util.List;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;

public interface GetRecruitingCurriculumV2UseCase {

    List<SummaryInfo> list(Long memberId, Long gisuId, Long challengerRoleId);

    DetailInfo getById(Long memberId, Long gisuId, Long challengerRoleId, Long curriculumId);

    PartInfo getPart(Long memberId, Long gisuId, Long challengerRoleId, ChallengerPart part);
}
