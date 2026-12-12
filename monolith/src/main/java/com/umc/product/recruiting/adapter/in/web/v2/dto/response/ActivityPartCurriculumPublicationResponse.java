package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;

import com.umc.product.recruiting.application.port.in.query.dto.ActivityPartCurriculumPublicationInfo;

public record ActivityPartCurriculumPublicationResponse(String revision, Instant updatedAt,
                                                        Instant requestedAt, Instant effectiveAt) {

    public static ActivityPartCurriculumPublicationResponse from(ActivityPartCurriculumPublicationInfo info) {
        return new ActivityPartCurriculumPublicationResponse(info.snapshot().revision(),
            info.snapshot().updatedAt(), info.requestedAt(), info.effectiveAt());
    }
}
