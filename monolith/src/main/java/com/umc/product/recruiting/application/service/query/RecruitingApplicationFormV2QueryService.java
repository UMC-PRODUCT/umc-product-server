package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationFormV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormV2Info;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingInterviewSlots;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingApplicationFormV2QueryService implements GetRecruitingApplicationFormV2UseCase {

    private final RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    private final RecruitingNoticeV2Finder noticeFinder;
    private final RecruitingApplicationFormSectionAssembler sectionAssembler;
    private final GetFormUseCase getFormUseCase;
    private final Clock clock;

    @Override
    public RecruitingApplicationFormV2Info getApplicationForm(Long memberId, Long noticeId) {
        Instant now = Instant.now(clock);
        RecruitingApplicant applicant = eligibilityEvaluator.getApplicant(memberId);
        RecruitingApplicationForm notice = noticeFinder.getVisibleNoticeOfSchool(noticeId, applicant.schoolId(), now);
        if (!notice.isAcceptingAt(now)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
        }
        return new RecruitingApplicationFormV2Info(
            notice.getRound().getId(),
            sectionAssembler.assemble(notice.getId(), getFormUseCase.getFormWithStructure(notice.getFormId())),
            RecruitingInterviewSlots.of(notice.getRound()).startTimes()
        );
    }
}
