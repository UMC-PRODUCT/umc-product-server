package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuDetailInfo;

public interface GetRecruitingGisuDetailUseCase {

    RecruitingGisuDetailInfo getById(Long gisuId, Long requesterMemberId);
}
