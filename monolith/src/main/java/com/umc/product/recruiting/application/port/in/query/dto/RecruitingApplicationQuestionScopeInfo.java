package com.umc.product.recruiting.application.port.in.query.dto;

import java.util.List;
import java.util.Set;

import com.umc.product.form.application.port.in.command.dto.AnswerCommand;

/**
 * @param checkboxQuestionIds 허용 문항 중 체크박스 문항. 같은 선택지를 두 번 보내도 한 번만 저장한다
 */
public record RecruitingApplicationQuestionScopeInfo(
    Set<Long> allowedQuestionIds,
    Set<Long> requiredQuestionIds,
    Set<Long> checkboxQuestionIds
) {

    public RecruitingApplicationQuestionScopeInfo {
        allowedQuestionIds = Set.copyOf(allowedQuestionIds);
        requiredQuestionIds = Set.copyOf(requiredQuestionIds);
        checkboxQuestionIds = Set.copyOf(checkboxQuestionIds);
    }

    public RecruitingApplicationQuestionScopeInfo(Set<Long> allowedQuestionIds, Set<Long> requiredQuestionIds) {
        this(allowedQuestionIds, requiredQuestionIds, Set.of());
    }

    /**
     * 체크박스 답의 같은 선택지를 한 번으로 줄인다. 하나만 고르는 문항의 중복은 form이 400으로 거절하도록 그대로 둔다.
     */
    public List<AnswerCommand> withoutRepeatedCheckboxOptions(List<AnswerCommand> answers) {
        return answers.stream()
            .map(answer -> checkboxQuestionIds.contains(answer.questionId()) && answer.selectedOptionIds() != null
                ? AnswerCommand.builder()
                    .questionId(answer.questionId())
                    .textValue(answer.textValue())
                    .selectedOptionIds(answer.selectedOptionIds().stream().distinct().toList())
                    .fileIds(answer.fileIds())
                    .times(answer.times())
                    .build()
                : answer)
            .toList();
    }
}
