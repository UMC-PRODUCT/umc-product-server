package com.umc.product.recruiting.application.port.in.query;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public interface ListRecruitingGisuV2UseCase {

    List<GisuInfo> list(Long requesterMemberId, Long challengerRoleId);
}
