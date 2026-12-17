package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaV2Info;

public interface GetRecruitingQuotaV2UseCase {

    RecruitingQuotaV2Info get(Long gisuId, Long chapterId, Long requesterMemberId);
}
