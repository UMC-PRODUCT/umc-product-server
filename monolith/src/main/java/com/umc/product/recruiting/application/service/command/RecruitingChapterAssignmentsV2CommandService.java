package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.command.ReplaceChapterAssignmentsUseCase;
import com.umc.product.organization.application.port.in.command.dto.ReplaceChapterAssignmentsCommand;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingChapterAssignmentsV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingChapterAssignmentsV2CommandService implements ReplaceRecruitingChapterAssignmentsV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetRecruitingGisuDetailV2UseCase gisuDetail;
    private final ReplaceChapterAssignmentsUseCase assignments;

    @Override
    public ChapterAssignmentsInfo replace(Long memberId, Long gisuId, ReplaceChapterAssignmentsCommand command) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)
            && !gisuDetail.getById(gisuId, memberId).canManage()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        return assignments.replace(gisuId, command);
    }
}
