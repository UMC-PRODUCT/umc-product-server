package com.umc.product.recruiting.application.service.query;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailV2Info;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingGisuV2QueryService implements GetRecruitingGisuDetailV2UseCase, ListRecruitingGisuV2UseCase {

    private final CheckChallengerAuthorityUseCase checkChallengerAuthorityUseCase;
    private final GetGisuUseCase getGisuUseCase;

    @Override
    public List<GisuInfo> list(Long requesterMemberId) {
        if (checkChallengerAuthorityUseCase.isSuperAdmin(requesterMemberId)) {
            return getGisuUseCase.getList();
        }
        var ids = checkChallengerAuthorityUseCase.listCentralMemberGisuIds(requesterMemberId);
        return ids.isEmpty() ? List.of() : getGisuUseCase.getByIds(ids).stream()
            .sorted(Comparator.comparing(GisuInfo::generation).reversed())
            .toList();
    }

    @Override
    public RecruitingGisuDetailV2Info getById(Long gisuId, Long requesterMemberId) {
        if (!checkChallengerAuthorityUseCase.isCentralMemberInGisu(requesterMemberId, gisuId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }

        GisuInfo gisu = getGisuUseCase.getById(gisuId);
        boolean canManage = checkChallengerAuthorityUseCase.isCentralCoreInGisu(requesterMemberId, gisuId);
        return RecruitingGisuDetailV2Info.of(gisu, canManage);
    }
}
