package com.umc.product.recruiting.application.service.query;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailInfo;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingGisuQueryService implements GetRecruitingGisuDetailUseCase {

    private final CheckChallengerAuthorityUseCase checkChallengerAuthorityUseCase;
    private final GetGisuUseCase getGisuUseCase;

    @Override
    public RecruitingGisuDetailInfo getById(Long gisuId, Long requesterMemberId) {
        if (!checkChallengerAuthorityUseCase.isCentralMemberInGisu(requesterMemberId, gisuId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }

        GisuInfo gisu = getGisuUseCase.getById(gisuId);
        boolean canManage = checkChallengerAuthorityUseCase.isCentralCoreInGisu(requesterMemberId, gisuId);
        return RecruitingGisuDetailInfo.of(gisu, canManage);
    }
}
