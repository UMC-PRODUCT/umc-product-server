package com.umc.product.recruiting.application.service.query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.organization.application.port.in.query.GetChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingChapterAssignmentsV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingChapterAssignmentsV2QueryService implements GetRecruitingChapterAssignmentsV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetRecruitingGisuDetailV2UseCase gisuDetail;
    private final GetChapterAssignmentsUseCase assignments;

    @Override
    public ChapterAssignmentsInfo getByGisuId(Long memberId, Long gisuId) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)
            && !authority.hasRoleTypeInGisu(memberId, gisuId, ChallengerRoleType.CHAPTER_PRESIDENT)
            && !gisuDetail.getById(gisuId, memberId).canManage()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        return assignments.getByGisuId(gisuId);
    }
}
