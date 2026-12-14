package com.umc.product.recruiting.application.service.command;

import org.springframework.stereotype.Component;

import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

import lombok.RequiredArgsConstructor;

/**
 * 제출할 지원서를 form 응답과 함께 작성 중 상태로 새로 만든다. 같은 트랜잭션에서 곧바로 제출한다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationDraftPreparer {

    private final SaveRecruitingApplicationPort saveApplicationPort;
    private final RecruitingApplicationKeyIssuer applicationKeyIssuer;
    private final RecruitingApplicationFormResponseWriter formResponseWriter;

    public RecruitingApplication prepare(
        RecruitingApplicationForm notice,
        RecruitingApplicant applicant,
        RecruitingApplicantProfile profile
    ) {
        String applicationKey = applicationKeyIssuer.issue(applicant.normalizedEmail());
        Long formResponseId = formResponseWriter.createDraft(notice.getFormId(), applicant.memberId());
        return saveApplicationPort.saveNew(RecruitingApplication.createMemberDraft(
            notice,
            formResponseId,
            applicant.memberId(),
            profile,
            applicationKey
        ));
    }
}
