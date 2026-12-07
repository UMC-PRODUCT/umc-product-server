package com.umc.product.recruiting.application.port.in.command.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.dto.AnswerCommand;

import lombok.Builder;

/**
 * 공고에 지원서를 한 번에 제출한다. 지원서 이름·이메일은 회원 이름·계정 이메일이고 2지망은 없다.
 */
@Builder
public record SubmitRecruitingApplicationV2Command(
    Long memberId,
    Long noticeId,
    ChallengerTrack firstChoice,
    List<Answer> answers,
    String submittedIp
) {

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
