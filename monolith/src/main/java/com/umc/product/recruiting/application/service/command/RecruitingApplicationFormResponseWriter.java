package com.umc.product.recruiting.application.service.command;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.command.dto.AnswerCommand;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormResponseCommand;
import com.umc.product.form.application.port.in.command.dto.SubmitDraftFormResponseCommand;
import com.umc.product.form.application.port.in.command.dto.UpdateDraftFormResponseCommand;
import com.umc.product.global.exception.BusinessException;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 지원서 제출에 쓰는 form 응답을 만들고, 답변을 저장하고, 제출한다.
 * 지원 가능 판정 뒤 운영진이 회차를 마감하면 form이 닫혀 FORM_NOT_PUBLISHED가 나오는데, 지원자에게는 모집 마감으로 알린다.
 * 그 밖의 form 오류는 그대로 둔다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationFormResponseWriter {

    /**
     * form 공개 계약 밖이라 FormErrorCode를 참조하지 못해 코드 값으로 맞춘다.
     */
    static final String FORM_NOT_PUBLISHED_CODE = "FORM-0028";

    private final ManageFormResponseUseCase manageFormResponseUseCase;

    public Long createDraft(Long formId, Long memberId) {
        return translateClosedForm(() -> manageFormResponseUseCase.createDraft(CreateDraftFormResponseCommand.builder()
            .formId(formId)
            .respondentMemberId(memberId)
            .build()));
    }

    public void submit(
        Long formResponseId,
        Long memberId,
        List<AnswerCommand> answers,
        RecruitingApplicationQuestionScopeInfo scope,
        String submittedIp
    ) {
        translateClosedForm(() -> {
            manageFormResponseUseCase.updateDraft(UpdateDraftFormResponseCommand.builder()
                .formResponseId(formResponseId)
                .requesterMemberId(memberId)
                .answers(answers)
                .build());
            manageFormResponseUseCase.submitDraft(SubmitDraftFormResponseCommand.builder()
                .formResponseId(formResponseId)
                .requesterMemberId(memberId)
                .submittedIp(submittedIp)
                .requiredQuestionIds(scope.requiredQuestionIds())
                .allowedQuestionIds(scope.allowedQuestionIds())
                .build());
            return null;
        });
    }

    private static <T> T translateClosedForm(Supplier<T> formCall) {
        try {
            return formCall.get();
        } catch (BusinessException exception) {
            if (FORM_NOT_PUBLISHED_CODE.equals(exception.getBaseCode().getCode())) {
                throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
            }
            throw exception;
        }
    }
}
