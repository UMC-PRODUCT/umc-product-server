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
    @NotNull List<@Valid @NotNull AnswerRequest> answers,
    @Schema(
        description = "지원자가 제출 버튼을 누른 시각. 응답으로 받은 `serverTime`에 그 뒤 지난 시간을 더해 보냅니다. "
            + "기록으로만 남기고 마감 판정에는 쓰지 않습니다. 마감 판정은 서버 도착 시각으로 합니다. "
            + "서버 도착 시각과 하루 넘게 차이 나면 남기지 않습니다",
        nullable = true,
        example = "2026-12-15T14:59:58.123Z"
    )
    Instant clientRequestedAt
) {

    public SubmitRecruitingApplicationV2Command toCommand(Long memberId, String submittedIp, Instant arrivedAt) {
        return SubmitRecruitingApplicationV2Command.builder()
            .memberId(memberId)
            .noticeId(noticeId)
            .firstChoice(firstChoice)
            .answers(answers.stream().map(AnswerRequest::toAnswer).toList())
            .submittedIp(submittedIp)
            .arrivedAt(arrivedAt)
            .clientRequestedAt(clientRequestedAt)
            .build();
    }

    @Schema(name = "SubmitRecruitingApplicationV2AnswerRequest", description = "문항 하나의 답변")
    public record AnswerRequest(
        @NotNull @Positive Long questionId,
        @Schema(description = "단답·장문 답. 포트폴리오 문항은 링크를 넣고, 이때 `fileIds`는 보내지 않습니다", nullable = true)
        String textValue,
        @Schema(description = "고른 선택지 ID", nullable = true)
        List<@NotNull Long> selectedOptionIds,
        @Schema(
            description = "포트폴리오 문항에 첨부한 PDF 파일 ID 하나. 포트폴리오 업로드 준비·완료 API로 올린 본인 파일만 됩니다. "
                + "링크(`textValue`)와 함께 보내거나 두 개 이상 보내면 `RECRUITING-0335`입니다",
            nullable = true
        )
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
