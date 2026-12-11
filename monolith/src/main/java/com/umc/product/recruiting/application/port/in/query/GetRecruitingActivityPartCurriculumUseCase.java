package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;

public interface GetRecruitingActivityPartCurriculumUseCase {

    Info get(Long memberId, Long gisuId, Long roleId, Long partId);

    record Info(RecruitingActivityPartInfo part, PartInfo curriculum) {
    }
}
