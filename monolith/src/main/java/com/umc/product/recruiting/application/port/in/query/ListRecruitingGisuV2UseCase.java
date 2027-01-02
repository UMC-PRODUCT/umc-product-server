package com.umc.product.recruiting.application.port.in.query;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.query.dto.GisuCreationEligibilityV2Info;

public interface ListRecruitingGisuV2UseCase {

    GisuCreationEligibilityV2Info getCreationEligibility(Long memberId, Long challengerRoleId);

    List<GisuInfo> list(Long requesterMemberId, Long challengerRoleId);
}
