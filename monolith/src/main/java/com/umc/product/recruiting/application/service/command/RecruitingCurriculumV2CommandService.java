package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.command.ReplaceCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.command.dto.curriculum.ReplaceCurriculumSettingsCommand;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingCurriculumV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingCurriculumV2CommandService implements ReplaceRecruitingCurriculumV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetRecruitingGisuDetailV2UseCase gisuDetail;
    private final GetGisuUseCase gisus;
    private final ReplaceCurriculumSettingsUseCase curriculums;

    @Override
    public PartInfo replace(Long memberId, Long gisuId, ChallengerPart part, ReplaceCurriculumSettingsCommand command) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)
            && !gisuDetail.getById(gisuId, memberId).canManage()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        gisus.getById(gisuId);
        return curriculums.replace(gisuId, part, command);
    }
}
