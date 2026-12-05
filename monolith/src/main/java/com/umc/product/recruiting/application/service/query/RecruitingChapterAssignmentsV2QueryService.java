package com.umc.product.recruiting.application.service.query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingChapterAssignmentsV2UseCase;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingChapterAssignmentsV2QueryService implements GetRecruitingChapterAssignmentsV2UseCase {

    private final RecruitingSettingsRoleSelection roleSelection;
    private final GetChapterAssignmentsUseCase assignments;

    @Override
    public ChapterAssignmentsInfo getByGisuId(Long memberId, Long gisuId, Long challengerRoleId) {
        var role = roleSelection.requireInGisu(memberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralMember() || role.chapterPresident());
        return assignments.getByGisuId(gisuId);
    }
}
