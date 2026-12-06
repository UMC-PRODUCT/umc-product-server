package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;

public record RecruitingQuotaPreviewV2Info(
    List<ChapterPreviewInfo> chapters
) {

    public record ChapterPreviewInfo(
        Long chapterId,
        String chapterName,
        List<SchoolPreviewInfo> schools
    ) {}

    public record SchoolPreviewInfo(
        Long schoolId,
        String schoolName,
        int plan,
        int design,
        int webPe,
        int mobilePe,
        int totalCount,
        int remainingPlan,
        int remainingDesign,
        int remainingWebPe,
        int remainingMobilePe,
        int remainingTotal
    ) {}
}
