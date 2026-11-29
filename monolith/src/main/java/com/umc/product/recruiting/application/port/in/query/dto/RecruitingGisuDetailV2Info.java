package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public record RecruitingGisuDetailV2Info(
    Long gisuId,
    Long generation,
    Instant startAt,
    Instant endAt,
    boolean active,
    boolean canManage
) {
    public static RecruitingGisuDetailV2Info of(GisuInfo gisu, boolean canManage) {
        return new RecruitingGisuDetailV2Info(
            gisu.gisuId(),
            gisu.generation(),
            gisu.startAt(),
            gisu.endAt(),
            gisu.isActive(),
            canManage
        );
    }
}
