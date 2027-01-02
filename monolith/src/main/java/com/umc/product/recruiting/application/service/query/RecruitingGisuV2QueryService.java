package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.GisuCreationEligibilityV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailV2Info;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingGisuV2QueryService implements GetRecruitingGisuDetailV2UseCase, ListRecruitingGisuV2UseCase {

    private final GetGisuUseCase getGisuUseCase;
    private final RecruitingSettingsRoleSelection roleSelection;
    private final RecruitingActivityPartPort activityParts;
    private final Clock clock;

    @Override
    public GisuCreationEligibilityV2Info getCreationEligibility(Long memberId, Long challengerRoleId) {
        var role = roleSelection.selectForGlobalSettings(memberId, challengerRoleId);
        if (!role.centralCore()) {
            return new GisuCreationEligibilityV2Info(false, null);
        }
        var opens = getGisuUseCase.findNextCreationTime();
        return new GisuCreationEligibilityV2Info(opens.filter(clock.instant()::isBefore).isEmpty(), opens.orElse(null));
    }

    @Override
    public List<GisuInfo> list(Long requesterMemberId, Long challengerRoleId) {
        var role = roleSelection.selectForGlobalSettings(requesterMemberId, challengerRoleId);
        if (role.centralCore()) {
            return getGisuUseCase.getList();
        }
        return getGisuUseCase.getByIds(Set.of(role.gisuId()));
    }

    @Override
    public RecruitingGisuDetailV2Info getById(Long gisuId, Long requesterMemberId, Long challengerRoleId) {
        var role = roleSelection.select(requesterMemberId, gisuId, challengerRoleId);
        RecruitingSettingsRoleSelection.require(role.withinGisu() || role.centralCore());
        boolean canManage = role.withinGisu() && role.centralCore();
        return RecruitingGisuDetailV2Info.of(getGisuUseCase.getById(gisuId), canManage, clock.instant(),
            activityParts.listByGisuId(gisuId));
    }
}
