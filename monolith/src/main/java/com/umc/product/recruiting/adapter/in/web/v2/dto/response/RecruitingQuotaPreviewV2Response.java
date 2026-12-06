package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaPreviewV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "자동 배정안 계산 응답")
public record RecruitingQuotaPreviewV2Response(
    @Schema(description = "지부별 자동 배정안")
    List<ChapterPreviewResponse> chapters
) {

    public static RecruitingQuotaPreviewV2Response from(RecruitingQuotaPreviewV2Info info) {
        return new RecruitingQuotaPreviewV2Response(
            info.chapters().stream().map(ChapterPreviewResponse::from).toList()
        );
    }

    @Schema(description = "지부별 자동 배정안")
    public record ChapterPreviewResponse(
        Long chapterId,
        String chapterName,
        List<SchoolPreviewResponse> schools
    ) {

        public static ChapterPreviewResponse from(RecruitingQuotaPreviewV2Info.ChapterPreviewInfo info) {
            return new ChapterPreviewResponse(
                info.chapterId(),
                info.chapterName(),
                info.schools().stream().map(SchoolPreviewResponse::from).toList()
            );
        }
    }

    @Schema(description = "학교별 자동 배정안")
    public record SchoolPreviewResponse(
        Long schoolId,
        String schoolName,
        @Schema(description = "기획 트랙 TO") int plan,
        @Schema(description = "디자인 트랙 TO") int design,
        @Schema(description = "웹 프로덕트 엔지니어 트랙 TO") int webPe,
        @Schema(description = "모바일 프로덕트 엔지니어 트랙 TO") int mobilePe,
        @Schema(description = "전체 TO 합계") int totalCount,
        @Schema(description = "기획 트랙 잔여 (지원인원 - 배정 TO)") int remainingPlan,
        @Schema(description = "디자인 트랙 잔여 (지원인원 - 배정 TO)") int remainingDesign,
        @Schema(description = "웹 프로덕트 엔지니어 트랙 잔여 (지원인원 - 배정 TO)") int remainingWebPe,
        @Schema(description = "모바일 프로덕트 엔지니어 트랙 잔여 (지원인원 - 배정 TO)") int remainingMobilePe,
        @Schema(description = "전체 잔여 합계") int remainingTotal
    ) {

        public static SchoolPreviewResponse from(RecruitingQuotaPreviewV2Info.SchoolPreviewInfo info) {
            return new SchoolPreviewResponse(
                info.schoolId(),
                info.schoolName(),
                info.plan(),
                info.design(),
                info.webPe(),
                info.mobilePe(),
                info.totalCount(),
                info.remainingPlan(),
                info.remainingDesign(),
                info.remainingWebPe(),
                info.remainingMobilePe(),
                info.remainingTotal()
            );
        }
    }
}
