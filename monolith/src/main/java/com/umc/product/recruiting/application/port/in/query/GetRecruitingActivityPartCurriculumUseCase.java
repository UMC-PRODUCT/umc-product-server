package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;
import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;

public interface GetRecruitingActivityPartCurriculumUseCase {

    Info get(Long memberId, Long gisuId, Long roleId, Long partId);

    record Info(RecruitingActivityPartInfo part, ActivityPartCurriculumDraftInfo curriculum, boolean canEdit,
                ActivityPartCurriculumPublicationInfo currentPublication,
                ActivityPartCurriculumPublicationInfo pendingPublication) {
    }
}
