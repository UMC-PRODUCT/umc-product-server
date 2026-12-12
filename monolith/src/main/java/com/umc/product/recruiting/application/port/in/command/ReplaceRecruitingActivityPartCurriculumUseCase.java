package com.umc.product.recruiting.application.port.in.command;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase.Info;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo.CurriculumInfo;

public interface ReplaceRecruitingActivityPartCurriculumUseCase {

    Info replace(Long memberId, Long gisuId, Long roleId, Long partId, String revision, List<CurriculumInfo> curriculums);
}
