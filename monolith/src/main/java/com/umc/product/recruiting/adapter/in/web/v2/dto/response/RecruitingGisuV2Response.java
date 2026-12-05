package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public record RecruitingGisuV2Response(Long gisuId, Long generation, Instant startAt, Instant endAt, boolean active) {

    public static RecruitingGisuV2Response from(GisuInfo info) {
        return new RecruitingGisuV2Response(
            info.gisuId(), info.generation(), info.startAt(), info.endAt(), info.isActive());
    }
}
