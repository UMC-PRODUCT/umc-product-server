package com.umc.product.test.adapter.in.web.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitResult;
import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitResult.Questions;

import io.swagger.v3.oas.annotations.media.Schema;

public record SeedRecruitingSubmitResponse(
    Long gisuId,
    Long schoolId,
    Long seasonId,
    @Schema(description = "공고 ID(회차 ID). 제출 요청의 noticeId")
    Long noticeId,
    @Schema(description = "시즌·회차·양식을 만든 SUPER_ADMIN 운영진 회원 ID. 지원자가 아니다")
    Long staffMemberId,
    @Schema(description = "공고 학교의 지원자 회원 ID. 모두 아직 지원하지 않았다")
    List<Long> memberIds,
    Instant documentStartAt,
    @Schema(description = "서류 마감 시각(documentEndAt). 이 시각부터 제출은 RECRUITING-0332")
    Instant deadline,
    ChallengerTrack track,
    Questions questions,
    @Schema(description = "POST /api/v2/recruiting/applications에 그대로 보낼 수 있는 본문")
    SubmitBody exampleSubmitBody
) {

    public static SeedRecruitingSubmitResponse from(SeedRecruitingSubmitResult result) {
        return new SeedRecruitingSubmitResponse(
            result.gisuId(),
            result.schoolId(),
            result.seasonId(),
            result.noticeId(),
            result.staffMemberId(),
            result.memberIds(),
            result.documentStartAt(),
            result.deadline(),
            result.track(),
            result.questions(),
            SubmitBody.of(result)
        );
    }

    /**
     * 필수 문항 셋(단답·단일 선택·장문)과 선택 체크박스 하나에 답한 제출 본문.
     */
    public record SubmitBody(Long noticeId, ChallengerTrack firstChoice, List<Answer> answers) {

        static SubmitBody of(SeedRecruitingSubmitResult result) {
            Questions questions = result.questions();
            return new SubmitBody(result.noticeId(), result.track(), List.of(
                Answer.text(questions.shortTextQuestionId(), "부하 테스트 자기소개"),
                Answer.choice(questions.singleChoiceQuestionId(), questions.singleChoiceOptionIds().get(0)),
                Answer.choice(questions.checkboxQuestionId(), questions.checkboxOptionIds().get(0)),
                Answer.text(questions.trackQuestionId(), "부하 테스트 웹 개발 경험")
            ));
        }
    }

    public record Answer(Long questionId, String textValue, List<Long> selectedOptionIds) {

        static Answer text(Long questionId, String textValue) {
            return new Answer(questionId, textValue, null);
        }

        static Answer choice(Long questionId, Long optionId) {
            return new Answer(questionId, null, List.of(optionId));
        }
    }
}
