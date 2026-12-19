package com.umc.product.recruiting.application.port.in.command.dto;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.dto.AnswerCommand;

import lombok.Builder;

/**
 * 공고에 지원서를 한 번에 제출한다. 지원서 이름·이메일은 회원 이름·계정 이메일이고 2지망은 없다.
 *
 * @param arrivedAt         요청이 서버에 도착한 시각. 마감 판정과 제출 시각에 쓴다
 * @param clientRequestedAt 지원자가 제출을 누른 시각(클라이언트 값, 없을 수 있음). 저장만 하고 판정에 쓰지 않는다.
 *                          도착 시각과 하루 넘게 차이 나면 버린다. 참고용 값이 DB 범위를 넘어 제출 전체를 실패시키지 않게 하려는 것이다
 */
@Builder
public record SubmitRecruitingApplicationV2Command(
    Long memberId,
    Long noticeId,
    ChallengerTrack firstChoice,
    List<Answer> answers,
    String submittedIp,
    Instant arrivedAt,
    Instant clientRequestedAt
) {

    private static final Duration CLIENT_TIME_TOLERANCE = Duration.ofDays(1);

    public SubmitRecruitingApplicationV2Command {
        Objects.requireNonNull(arrivedAt, "arrivedAt");
        if (clientRequestedAt != null && !isNear(clientRequestedAt, arrivedAt)) {
            clientRequestedAt = null;
        }
    }

    private static boolean isNear(Instant clientRequestedAt, Instant arrivedAt) {
        return !clientRequestedAt.isBefore(arrivedAt.minus(CLIENT_TIME_TOLERANCE))
            && !clientRequestedAt.isAfter(arrivedAt.plus(CLIENT_TIME_TOLERANCE));
    }

    public List<AnswerCommand> answerCommands() {
        return answers.stream().map(Answer::toAnswerCommand).toList();
    }

    public record Answer(
        Long questionId,
        String textValue,
        List<Long> selectedOptionIds,
        List<String> fileIds,
        List<Instant> times
    ) {

        AnswerCommand toAnswerCommand() {
            return AnswerCommand.builder()
                .questionId(questionId)
                .textValue(textValue)
                .selectedOptionIds(selectedOptionIds)
                .fileIds(fileIds)
                .times(times)
                .build();
        }
    }
}
