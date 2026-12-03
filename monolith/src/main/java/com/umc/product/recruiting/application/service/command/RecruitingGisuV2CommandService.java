package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingGisuV2CommandService implements ManageRecruitingGisuV2UseCase {

    private final CheckChallengerAuthorityUseCase authority;
    private final ManageGisuUseCase manageGisu;
    private final GetGisuUseCase getGisu;
    private final LoadRecruitingSeasonPort seasons;

    @Override
    public GisuInfo create(Long memberId, CreateGisuCommand command) {
        if (!authority.isCentralCoreInAnyGisu(memberId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        return getGisu.getById(manageGisu.create(command));
    }

    @Override
    public GisuInfo update(Long memberId, Long gisuId, ReviseGisuCommand command) {
        requireManager(memberId, gisuId);
        manageGisu.update(gisuId, command);
        return getGisu.getById(gisuId);
    }

    @Override
    public void delete(Long memberId, Long gisuId) {
        requireManager(memberId, gisuId);
        if (!seasons.listByGisuId(gisuId).isEmpty()) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_HAS_ASSOCIATED_CHAPTERS,
                "연결된 모집 시즌이 있어 기수를 삭제할 수 없어요.");
        }
        manageGisu.deleteGisuForSettings(gisuId);
    }

    private void requireManager(Long memberId, Long gisuId) {
        if (!authority.isCentralCoreInGisu(memberId, gisuId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }
}
