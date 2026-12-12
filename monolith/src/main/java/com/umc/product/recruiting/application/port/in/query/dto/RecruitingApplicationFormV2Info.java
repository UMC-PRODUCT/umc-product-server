package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

public record RecruitingApplicationFormV2Info(
    Long noticeId,
    List<RecruitingApplicationFormSectionInfo> sections,
    List<Instant> interviewSlots
) {
}
