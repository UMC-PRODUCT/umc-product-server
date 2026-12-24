package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingGisuWithPartsInfo;

public record RecruitingGisuWithPartsV2Response(Long gisuId, Long generation, Instant startAt, Instant endAt,
                                               boolean active, List<RecruitingActivityPartInfo> parts) {
    public static RecruitingGisuWithPartsV2Response from(RecruitingGisuWithPartsInfo info) {
        var gisu = info.gisu();
        return new RecruitingGisuWithPartsV2Response(
            gisu.gisuId(), gisu.generation(), gisu.startAt(), gisu.endAt(), gisu.isActive(), info.parts());
    }
}
