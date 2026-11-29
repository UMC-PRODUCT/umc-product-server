package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public record RecruitingGisuDetailInfo(
    Long gisuId,
    Long generation,
    Instant startAt,
    Instant endAt,
    boolean active,
    boolean canManage
) {
    public static RecruitingGisuDetailInfo of(GisuInfo gisu, boolean canManage) {
        return new RecruitingGisuDetailInfo(
            gisu.gisuId(),
            gisu.generation(),
            gisu.startAt(),
            gisu.endAt(),
            gisu.isActive(),
            canManage
        );
    }
}
