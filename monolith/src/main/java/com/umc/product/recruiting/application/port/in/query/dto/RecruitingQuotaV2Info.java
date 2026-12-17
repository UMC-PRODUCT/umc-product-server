package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;

public record RecruitingQuotaV2Info(
    TrackApplicantCount totalApplicantCount,
    Instant aggregatedAt,
    List<ChapterQuotaInfo> chapters,
    String revision,
    List<Long> editableSchoolIds,
    List<Long> autoAssignableChapterIds
) {

    public record TrackApplicantCount(long plan, long design, long webPe, long mobilePe) {

        public static TrackApplicantCount zero() {
            return new TrackApplicantCount(0, 0, 0, 0);
        }
    }

    public record ChapterQuotaInfo(
        Long chapterId,
        String chapterName,
        TrackApplicantCount chapterApplicantCount,
        List<SchoolQuotaInfo> schools
    ) {}

    public record SchoolQuotaInfo(
        Long schoolId,
        String schoolName,
        int plan,
        int design,
        int webPe,
        int mobilePe,
        int totalCount,
        boolean isSet,
        Instant lastModifiedAt
    ) {}
}
