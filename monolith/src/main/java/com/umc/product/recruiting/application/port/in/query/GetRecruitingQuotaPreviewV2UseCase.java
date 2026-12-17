package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaPreviewV2Info;

public interface GetRecruitingQuotaPreviewV2UseCase {

    RecruitingQuotaPreviewV2Info computePreview(Long gisuId, Long chapterId, Long requesterMemberId);
}
