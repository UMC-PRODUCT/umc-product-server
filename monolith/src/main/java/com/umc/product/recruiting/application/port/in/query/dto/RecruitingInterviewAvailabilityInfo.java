package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

public record RecruitingInterviewAvailabilityInfo(
    Long applicationId,
    Long roundId,
    List<Instant> availableTimes
) {
}
