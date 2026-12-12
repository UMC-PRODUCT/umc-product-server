package com.umc.product.recruiting.application.port.in.command;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;

public interface PublishRecruitingActivityPartCurriculumUseCase {

    ActivityPartCurriculumPublicationInfo publish(Long memberId, Long gisuId, Long roleId, Long partId, String revision);
}
