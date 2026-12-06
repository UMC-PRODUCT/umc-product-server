package com.umc.product.recruiting.application.port.in.command.dto;

import java.util.List;

public record SaveRecruitingQuotaV2Command(
    Long gisuId,
    String revision,
    List<SchoolQuotaEntry> schools,
    Long requesterMemberId
) {

    public record SchoolQuotaEntry(
        Long schoolId,
        int plan,
        int design,
        int webPe,
        int mobilePe
    ) {}
}
