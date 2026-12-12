package com.umc.product.recruiting.application.service.query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.out.ActivityPartCurriculumDraftPort;
import com.umc.product.recruiting.application.service.RecruitingActivityPartAccess;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingActivityPartCurriculumQueryService implements GetRecruitingActivityPartCurriculumUseCase {

    private final RecruitingActivityPartAccess access;
    private final ActivityPartCurriculumDraftPort drafts;

    @Override
    public Info get(Long memberId, Long gisuId, Long roleId, Long partId) {
        var selection = access.require(memberId, gisuId, roleId, partId, false);
        return new Info(selection.part(), selection.canEdit() ? drafts.read(partId) : ActivityPartCurriculumDraftInfo.empty(),
            selection.canEdit());
    }
}
