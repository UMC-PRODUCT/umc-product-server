package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;
import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuWithPartsInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class RecruitingGisuV2CommandService implements ManageRecruitingGisuV2UseCase {

    private final ManageGisuUseCase manageGisu;
    private final GetGisuUseCase getGisu;
    private final LoadRecruitingSeasonPort seasons;
    private final RecruitingSettingsInitializerPort initializers;
    private final RecruitingSettingsRoleSelection roleSelection;
    private final RecruitingActivityPartPort activityParts;
    private final Clock clock;

    @Override
    public RecruitingGisuWithPartsInfo create(Long memberId, Long challengerRoleId, CreateGisuCommand command, List<String> partNames) {
        var role = roleSelection.selectForGlobalSettings(memberId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralCore());
        List<String> names = partNames.stream().map(String::strip).toList();
        if (names.stream().anyMatch(String::isBlank) || new HashSet<>(names).size() != names.size()) {
            throw new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NAMES_INVALID);
        }
        Long gisuId = manageGisu.create(command);
        activityParts.saveAll(gisuId, names);
        if (challengerRoleId != null) {
            initializers.save(gisuId, memberId);
        }
        return RecruitingGisuWithPartsInfo.of(getGisu.getById(gisuId), activityParts.listByGisuId(gisuId));
    }

    @Override
    public GisuInfo update(Long memberId, Long gisuId, Long challengerRoleId, ReviseGisuCommand command) {
        requireManager(memberId, gisuId, challengerRoleId);
        manageGisu.update(gisuId, command);
        return getGisu.getById(gisuId);
    }

    @Override
    public void delete(Long memberId, Long gisuId, Long challengerRoleId) {
        requireManager(memberId, gisuId, challengerRoleId);
        if (!clock.instant().isBefore(getGisu.getById(gisuId).endAt())) {
            throw new OrganizationDomainException(OrganizationErrorCode.ENDED_GISU_DELETE_FORBIDDEN);
        }
        if (!seasons.listByGisuId(gisuId).isEmpty()) {
            throw new OrganizationDomainException(OrganizationErrorCode.GISU_HAS_ASSOCIATED_CHAPTERS,
                "연결된 모집 시즌이 있어 기수를 삭제할 수 없어요.");
        }
        manageGisu.deleteGisuForSettings(gisuId);
    }

    private void requireManager(Long memberId, Long gisuId, Long challengerRoleId) {
        var role = roleSelection.requireInGisu(memberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.centralCore());
    }
}
