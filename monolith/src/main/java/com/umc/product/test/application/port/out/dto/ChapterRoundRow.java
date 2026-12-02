package com.umc.product.test.application.port.out.dto;

import java.time.Instant;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;

public record ChapterRoundRow(
    Long roundId,
    MatchingType type,
    MatchingPhase phase,
    Instant startsAt,
    Instant endsAt,
    Instant decisionDeadline,
    Instant resultPublishAt,
    Instant resultPublishedAt
) {
}
