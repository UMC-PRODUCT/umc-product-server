package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaV2Info;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 TO 조회 응답")
public record RecruitingQuotaV2Response(
    @Schema(description = "전체 지원자 현황 (트랙별 지원자 수)")
    TrackApplicantCountResponse totalApplicantCount,
    @Schema(description = "지원자 수 집계 시각")
    Instant aggregatedAt,
    @Schema(description = "지부별 TO 정보")
    List<ChapterQuotaResponse> chapters,
    @Schema(description = "TO 데이터 revision (낙관적 잠금용). 설정된 TO 없으면 null")
    String revision,
    @Schema(description = "요청자가 TO를 직접 편집할 수 있는 학교 ID 목록")
    List<Long> editableSchoolIds,
    @Schema(description = "요청자가 자동 배정을 실행할 수 있는 지부 ID 목록")
    List<Long> autoAssignableChapterIds
) {

    public static RecruitingQuotaV2Response from(RecruitingQuotaV2Info info) {
        return new RecruitingQuotaV2Response(
            TrackApplicantCountResponse.from(info.totalApplicantCount()),
            info.aggregatedAt(),
            info.chapters().stream().map(ChapterQuotaResponse::from).toList(),
            info.revision(),
            info.editableSchoolIds(),
            info.autoAssignableChapterIds()
        );
    }

    @Schema(description = "트랙별 지원자 수")
    public record TrackApplicantCountResponse(
        @Schema(description = "기획 트랙 지원자 수") long plan,
        @Schema(description = "디자인 트랙 지원자 수") long design,
        @Schema(description = "웹 프로덕트 엔지니어 트랙 지원자 수") long webPe,
        @Schema(description = "모바일 프로덕트 엔지니어 트랙 지원자 수") long mobilePe
    ) {

        public static TrackApplicantCountResponse from(RecruitingQuotaV2Info.TrackApplicantCount count) {
            return new TrackApplicantCountResponse(count.plan(), count.design(), count.webPe(), count.mobilePe());
        }
    }

    @Schema(description = "지부별 TO 정보")
    public record ChapterQuotaResponse(
        Long chapterId,
        String chapterName,
        @Schema(description = "이 지부 소속 학교들의 트랙별 지원자 합산")
        TrackApplicantCountResponse chapterApplicantCount,
        List<SchoolQuotaResponse> schools
    ) {

        public static ChapterQuotaResponse from(RecruitingQuotaV2Info.ChapterQuotaInfo info) {
            return new ChapterQuotaResponse(
                info.chapterId(),
                info.chapterName(),
                TrackApplicantCountResponse.from(info.chapterApplicantCount()),
                info.schools().stream().map(SchoolQuotaResponse::from).toList()
            );
        }
    }

    @Schema(description = "학교별 TO 정보")
    public record SchoolQuotaResponse(
        Long schoolId,
        String schoolName,
        @Schema(description = "기획 트랙 TO") int plan,
        @Schema(description = "디자인 트랙 TO") int design,
        @Schema(description = "웹 프로덕트 엔지니어 트랙 TO") int webPe,
        @Schema(description = "모바일 프로덕트 엔지니어 트랙 TO") int mobilePe,
        @Schema(description = "전체 TO 합계") int totalCount,
        @Schema(description = "TO 설정 여부") boolean isSet,
        @Schema(description = "TO 최종 수정 시각. isSet=false면 null") Instant lastModifiedAt
    ) {

        public static SchoolQuotaResponse from(RecruitingQuotaV2Info.SchoolQuotaInfo info) {
            return new SchoolQuotaResponse(
                info.schoolId(),
                info.schoolName(),
                info.plan(),
                info.design(),
                info.webPe(),
                info.mobilePe(),
                info.totalCount(),
                info.isSet(),
                info.lastModifiedAt()
            );
        }
    }
}
