package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Component;

import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormResponseCommand;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

import lombok.RequiredArgsConstructor;

/**
 * 제출할 작성 중 지원서를 마련한다. 같은 공고에 본인 작성 중 지원서가 있으면 이어 쓰고, 없으면 form 응답과 함께 새로 만든다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationDraftPreparer {

    private final LoadRecruitingApplicationPort loadApplicationPort;
    private final SaveRecruitingApplicationPort saveApplicationPort;
    private final RecruitingApplicationValidationService validationService;
    private final RecruitingApplicationKeyIssuer applicationKeyIssuer;
    private final ManageFormResponseUseCase manageFormResponseUseCase;

    /**
     * @param resumableDraftId 이어서 제출할 본인 작성 중 지원서 ID. 없으면 null
     */
    public RecruitingApplication prepare(
        Long resumableDraftId,
        RecruitingApplicationForm notice,
        RecruitingApplicant applicant,
        RecruitingApplicantProfile profile
    ) {
        if (resumableDraftId != null) {
            return resume(resumableDraftId, applicant, profile);
        }
        return createNew(notice, applicant, profile);
    }

    private RecruitingApplication resume(
        Long draftId,
        RecruitingApplicant applicant,
        RecruitingApplicantProfile profile
    ) {
        RecruitingApplication draft = loadApplicationPort.getByIdWithDetailsForUpdate(draftId);
        validationService.validateFormResponseOwnership(draft, applicant.memberId());
        draft.updateDraft(applicant.memberId(), profile);
        return draft;
    }

    private RecruitingApplication createNew(
        RecruitingApplicationForm notice,
        RecruitingApplicant applicant,
        RecruitingApplicantProfile profile
    ) {
        String applicationKey = applicationKeyIssuer.issue(applicant.normalizedEmail());
        Long formResponseId = manageFormResponseUseCase.createDraft(CreateDraftFormResponseCommand.builder()
            .formId(notice.getFormId())
            .respondentMemberId(applicant.memberId())
            .build());
        return saveApplicationPort.saveNew(RecruitingApplication.createMemberDraft(
            notice,
            formResponseId,
            applicant.memberId(),
            profile,
            applicationKey
        ));
    }
}
