package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailV2Info;

public interface GetRecruitingGisuDetailV2UseCase {

    RecruitingGisuDetailV2Info getById(Long gisuId, Long requesterMemberId, Long challengerRoleId);
}
