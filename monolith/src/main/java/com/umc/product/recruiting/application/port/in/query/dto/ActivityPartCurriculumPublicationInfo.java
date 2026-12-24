package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

public record ActivityPartCurriculumPublicationInfo(ActivityPartCurriculumDraftInfo snapshot, Instant requestedAt,
                                                    Instant effectiveAt) {
}
