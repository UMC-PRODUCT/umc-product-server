package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;

public record RecruitingGisuWithPartsInfo(GisuInfo gisu, List<RecruitingActivityPartInfo> parts) {
    public static RecruitingGisuWithPartsInfo of(GisuInfo gisu, List<RecruitingActivityPartInfo> parts) {
        return new RecruitingGisuWithPartsInfo(gisu, parts);
    }
}
