package com.umc.product.recruiting.application.service.query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.curriculum.application.port.in.query.GetCurriculumSettingsUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingActivityPartCurriculumQueryService implements GetRecruitingActivityPartCurriculumUseCase {

    private final RecruitingActivityPartAccess access;
    private final GetCurriculumSettingsUseCase curriculums;

    @Override
    public Info get(Long memberId, Long gisuId, Long roleId, Long partId) {
        var part = access.require(memberId, gisuId, roleId, partId);
        return new Info(part, curriculums.getActivityPart(gisuId, partId));
    }
}
