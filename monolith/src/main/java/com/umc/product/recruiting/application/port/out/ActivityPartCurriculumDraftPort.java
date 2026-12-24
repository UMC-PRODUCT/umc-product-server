package com.umc.product.recruiting.application.port.out;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumDraftInfo;

public interface ActivityPartCurriculumDraftPort {

    ActivityPartCurriculumDraftInfo read(Long partId);

    void lock(Long partId);

    void save(Long partId, ActivityPartCurriculumDraftInfo draft);
}
