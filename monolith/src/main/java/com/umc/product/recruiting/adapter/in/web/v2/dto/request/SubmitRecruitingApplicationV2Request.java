package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SubmitRecruitingApplicationV2Request(
    @Schema(description = "공고 ID(회차 ID)")
    @NotNull @Positive Long noticeId,
    @Schema(description = "희망 파트")
    @NotNull ChallengerTrack firstChoice,
    @Schema(description = "문항별 답변. 공통 섹션과 희망 파트 섹션의 문항에만 답합니다")
    @NotNull List<@Valid @NotNull AnswerRequest> answers
) {

    public SubmitRecruitingApplicationV2Command toCommand(Long memberId, String submittedIp) {
        return SubmitRecruitingApplicationV2Command.builder()
            .memberId(memberId)
            .noticeId(noticeId)
            .firstChoice(firstChoice)
            .answers(answers.stream().map(AnswerRequest::toAnswer).toList())
            .submittedIp(submittedIp)
            .build();
    }

    @Schema(name = "SubmitRecruitingApplicationV2AnswerRequest", description = "문항 하나의 답변")
    public record AnswerRequest(
        @NotNull @Positive Long questionId,
        @Schema(description = "단답·장문 답", nullable = true)
        String textValue,
        @Schema(description = "고른 선택지 ID", nullable = true)
        List<@NotNull Long> selectedOptionIds,
        @Schema(description = "첨부한 포트폴리오 파일 ID", nullable = true)
        List<@NotNull String> fileIds,
        @Schema(description = "고른 면접 가능 시간 칸의 시작 시각", nullable = true)
        List<@NotNull Instant> times
    ) {
        SubmitRecruitingApplicationV2Command.Answer toAnswer() {
            return new SubmitRecruitingApplicationV2Command.Answer(
                questionId,
                textValue,
                selectedOptionIds,
                fileIds,
                times
            );
        }
    }
}
