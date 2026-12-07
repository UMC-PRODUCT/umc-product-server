package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingRound;

/**
 * 내 지원서에 제출한 답변. 섹션·문항은 지원서 양식 조회와 같은 모양이고, 문항마다 답을 {@code answersByQuestionId}로 붙인다.
 */
public record RecruitingSubmittedAnswersV2Info(
    Long applicationId,
    Long noticeId,
    String noticeTitle,
    String schoolName,
    String schoolLogoImageUrl,
    ChallengerTrack appliedTrack,
    Instant submittedAt,
    List<Instant> interviewSlots,
    List<RecruitingApplicationFormSectionInfo> sections,
    Map<Long, SubmittedAnswer> answersByQuestionId
) {

    /**
     * 학교를 찾지 못했으면 {@code school}이 null이고 학교 이름·로고를 비운다.
     */
    public static RecruitingSubmittedAnswersV2Info of(
        RecruitingApplication application,
        SchoolDetailInfo school,
        List<Instant> interviewSlots,
        List<RecruitingApplicationFormSectionInfo> sections,
        Map<Long, SubmittedAnswer> answersByQuestionId
    ) {
        RecruitingRound round = application.getRound();
        return new RecruitingSubmittedAnswersV2Info(
            application.getId(),
            round.getId(),
            round.getTitle(),
            school == null ? null : school.schoolName(),
            school == null ? null : school.logoImageUrl(),
            application.getFirstChoice(),
            application.getSubmittedAt(),
            interviewSlots,
            sections,
            answersByQuestionId
        );
    }

    /**
     * 문항 하나에 제출한 답. 문항 유형에 맞는 칸만 채우고 나머지는 null 또는 빈 목록이다.
     */
    public record SubmittedAnswer(
        String text,
        List<SelectedOption> selectedOptions,
        List<SubmittedFile> files,
        List<Instant> times
    ) {

        public static final SubmittedAnswer EMPTY = new SubmittedAnswer(null, List.of(), List.of(), List.of());
    }

    /**
     * 고른 선택지. 내용은 답할 때의 스냅샷이고, 선택지가 지워졌으면 {@code optionId}가 null이다.
     */
    public record SelectedOption(
        Long optionId,
        String content
    ) {
    }

    /**
     * 첨부 파일. 제출 뒤 지원자가 파일을 지웠으면 이름·주소가 null이고 {@code deleted}가 true다.
     */
    public record SubmittedFile(
        String fileId,
        String fileName,
        String fileUrl,
        boolean deleted
    ) {

        public static SubmittedFile deleted(String fileId) {
            return new SubmittedFile(fileId, null, null, true);
        }
    }
}
