package com.umc.product.recruiting.application.service.query;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.curriculum.application.port.in.query.GetCurriculumSettingsUseCase;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingCurriculumV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecruitingCurriculumV2QueryService implements GetRecruitingCurriculumV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final GetRecruitingGisuDetailV2UseCase gisuDetail;
    private final GetGisuUseCase gisus;
    private final GetCurriculumSettingsUseCase curriculum;

    @Override
    public List<SummaryInfo> list(Long memberId, Long gisuId) {
        requireRead(memberId, gisuId);
        return curriculum.list(gisuId);
    }

    @Override
    public DetailInfo getById(Long memberId, Long gisuId, Long curriculumId) {
        requireRead(memberId, gisuId);
        return curriculum.getById(gisuId, curriculumId);
    }

    @Override
    public PartInfo getPart(Long memberId, Long gisuId, ChallengerPart part) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)
            && !gisuDetail.getById(gisuId, memberId).canManage()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        gisus.getById(gisuId);
        return curriculum.getPart(gisuId, part);
    }

    private void requireRead(Long memberId, Long gisuId) {
        if (!authority.isCentralMemberInGisu(memberId, gisuId)
            && !authority.hasAnyRoleTypeInGisu(memberId, gisuId, ChallengerRoleType.CHAPTER_PRESIDENT,
                ChallengerRoleType.SCHOOL_PRESIDENT, ChallengerRoleType.SCHOOL_VICE_PRESIDENT,
                ChallengerRoleType.SCHOOL_PART_LEADER, ChallengerRoleType.SCHOOL_ETC_ADMIN)
            && !gisuDetail.getById(gisuId, memberId).canManage()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        gisus.getById(gisuId);
    }
}
