package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.domain.enums.QuestionType;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormSectionInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info.SubmittedAnswer;
import com.umc.product.recruiting.domain.enums.RecruitingFormSectionType;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "리크루팅 V2 내 지원서에 제출한 답변")
public record RecruitingSubmittedAnswersV2Response(
    Long applicationId,
    @Schema(description = "공고 ID(회차 ID)")
    Long noticeId,
    @Schema(description = "공고 제목(회차 제목)")
    String noticeTitle,
    @Schema(description = "지원한 학교 이름. 학교 자체가 지워졌을 때만 null", nullable = true)
    String schoolName,
    @Schema(description = "지원한 학교 로고 이미지 주소. 로고가 없거나 학교가 지워졌으면 null", nullable = true)
    String schoolLogoImageUrl,
    @Schema(description = "지원한 파트(1지망)")
    ChallengerTrack appliedTrack,
    @Schema(description = "제출 시각. 제출 시각이 없는 옛 지원서만 null", nullable = true)
    Instant submittedAt,
    @Schema(description = "지금 회차의 면접 가능 시간 칸 시작 시각(30분 칸). 지원서 양식 조회와 같은 값. 면접이 없는 회차는 빈 배열")
    List<Instant> interviewSlots,
    @Schema(description = "공통 섹션과 지원한 파트의 섹션. 폼 순서. 문항은 내가 답한 문항")
    List<Section> sections
) {
    public static RecruitingSubmittedAnswersV2Response from(RecruitingSubmittedAnswersV2Info info) {
        return new RecruitingSubmittedAnswersV2Response(
            info.applicationId(),
            info.noticeId(),
            info.noticeTitle(),
            info.schoolName(),
            info.schoolLogoImageUrl(),
            info.appliedTrack(),
            info.submittedAt(),
            info.interviewSlots(),
            info.sections().stream().map(section -> Section.from(section, info.answersByQuestionId())).toList()
        );
    }

    @Schema(name = "RecruitingSubmittedAnswersV2Section", description = "제출한 지원서 섹션")
    public record Section(
        Long sectionId,
        @Schema(description = "COMMON(모든 지원자) 또는 TRACK(그 파트 지원자)")
        RecruitingFormSectionType type,
        @Schema(description = "TRACK 섹션의 파트. COMMON이면 null", nullable = true)
        ChallengerTrack track,
        String title,
        @Schema(nullable = true)
        String description,
        Long orderNo,
        List<Question> questions
    ) {
        static Section from(RecruitingApplicationFormSectionInfo info, Map<Long, SubmittedAnswer> answers) {
            return new Section(
                info.sectionId(),
                info.type(),
                info.track(),
                info.title(),
                info.description(),
                info.orderNo(),
                info.questions().stream()
                    .map(question -> Question.from(
                        question,
                        answers.getOrDefault(question.questionId(), SubmittedAnswer.EMPTY)
                    ))
                    .toList()
            );
        }
    }

    @Schema(name = "RecruitingSubmittedAnswersV2Question", description = "제출한 지원서 문항과 답")
    public record Question(
        Long questionId,
        String title,
        @Schema(nullable = true)
        String description,
        QuestionType type,
        boolean required,
        Long orderNo,
        @Schema(description = "문항의 지금 선택지 전체. 선택형이 아니면 빈 배열")
        List<RecruitingApplicationFormV2Response.Option> options,
        Answer answer
    ) {
        static Question from(RecruitingApplicationFormSectionInfo.Question info, SubmittedAnswer answer) {
            return new Question(
                info.questionId(),
                info.title(),
                info.description(),
                info.type(),
                info.required(),
                info.orderNo(),
                info.options().stream().map(RecruitingApplicationFormV2Response.Option::from).toList(),
                Answer.from(answer)
            );
        }
    }

    @Schema(name = "RecruitingSubmittedAnswersV2Answer", description = "제출한 답. 문항 유형에 맞는 칸만 채운다")
    public record Answer(
        @Schema(description = "단답·장문·링크·기타 입력", nullable = true)
        String text,
        @Schema(description = "고른 선택지")
        List<SelectedOption> selectedOptions,
        @Schema(description = "첨부 파일. ID 순")
        List<File> files,
        @Schema(description = "고른 면접 가능 시간 칸 시작 시각, 오름차순. 지금 interviewSlots 밖의 시각도 그대로 준다")
        List<Instant> times
    ) {
        static Answer from(SubmittedAnswer answer) {
            return new Answer(
                answer.text(),
                answer.selectedOptions().stream().map(SelectedOption::from).toList(),
                answer.files().stream().map(File::from).toList(),
                answer.times()
            );
        }
    }

    @Schema(name = "RecruitingSubmittedAnswersV2SelectedOption", description = "고른 선택지")
    public record SelectedOption(
        @Schema(description = "선택지 ID. 제출 뒤 선택지가 지워졌으면 null", nullable = true)
        Long optionId,
        @Schema(description = "답할 때의 선택지 내용")
        String content
    ) {
        static SelectedOption from(RecruitingSubmittedAnswersV2Info.SelectedOption info) {
            return new SelectedOption(info.optionId(), info.content());
        }
    }

    @Schema(name = "RecruitingSubmittedAnswersV2File", description = "첨부 파일")
    public record File(
        String fileId,
        @Schema(description = "올린 파일 이름. 지워진 파일이면 null", nullable = true)
        String fileName,
        @Schema(description = "60분 동안 쓸 수 있는 열람 주소. 지워진 파일이면 null", nullable = true)
        String fileUrl,
        @Schema(description = "제출 뒤 지원자가 파일을 지웠으면 true")
        boolean deleted
    ) {
        static File from(RecruitingSubmittedAnswersV2Info.SubmittedFile info) {
            return new File(info.fileId(), info.fileName(), info.fileUrl(), info.deleted());
        }
    }
}
