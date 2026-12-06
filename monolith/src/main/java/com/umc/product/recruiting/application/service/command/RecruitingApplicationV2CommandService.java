package com.umc.product.recruiting.application.service.command;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.command.dto.AnswerCommand;
import com.umc.product.form.application.port.in.command.dto.SubmitDraftFormResponseCommand;
import com.umc.product.form.application.port.in.command.dto.UpdateDraftFormResponseCommand;
import com.umc.product.recruiting.application.port.in.command.SubmitRecruitingApplicationV2UseCase;
import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationQuestionScopeUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationSubmittedV2Info;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationEligibility;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

import lombok.RequiredArgsConstructor;

/**
 * 지원서 제출 순서만 잡는다. 규칙은 판단 묶음·정책·답변 검사·작성 중 지원서 준비·form이 각각 맡는다.
 * 한 트랜잭션이라 중간에 실패하면 지원서·form 응답·답변이 하나도 남지 않는다.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class RecruitingApplicationV2CommandService implements SubmitRecruitingApplicationV2UseCase {

    private final RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    private final RecruitingConcurrencyLockService concurrencyLockService;
    private final GetRecruitingApplicationQuestionScopeUseCase getQuestionScopeUseCase;
    private final RecruitingApplicationAnswerGuard answerGuard;
    private final RecruitingApplicationDraftPreparer draftPreparer;
    private final ManageFormResponseUseCase manageFormResponseUseCase;
    private final SaveRecruitingApplicationPort saveApplicationPort;
    private final Clock clock;

    @Override
    public RecruitingApplicationSubmittedV2Info submit(SubmitRecruitingApplicationV2Command command) {
        Instant now = clock.instant();
        RecruitingApplicant applicant = eligibilityEvaluator.getApplicant(command.memberId());
        RecruitingApplicationForm notice = eligibilityEvaluator.getTarget(command.noticeId(), now);
        concurrencyLockService.lockNewApplicant(notice.getRound(), applicant.memberId(), applicant.normalizedEmail());
        RecruitingApplicationEligibility eligibility = eligibilityEvaluator.evaluate(notice, applicant, now);
        eligibility.requireApplicable();

        RecruitingApplicantProfile profile = RecruitingApplicantProfile.create(
            notice.getRound(),
            applicant.name(),
            applicant.email(),
            command.firstChoice(),
            null
        );
        RecruitingApplicationQuestionScopeInfo scope = getQuestionScopeUseCase.getQuestionScope(
            notice.getId(),
            command.firstChoice(),
            null
        );
        List<AnswerCommand> answers = command.answerCommands();
        answerGuard.check(answers, scope, notice.getRound(), applicant.memberId());

        RecruitingApplication application = draftPreparer.prepare(
            eligibility.resumableDraftId(),
            notice,
            applicant,
            profile
        );
        manageFormResponseUseCase.updateDraft(UpdateDraftFormResponseCommand.builder()
            .formResponseId(application.getFormResponseId())
            .requesterMemberId(applicant.memberId())
            .answers(answers)
            .build());
        manageFormResponseUseCase.submitDraft(SubmitDraftFormResponseCommand.builder()
            .formResponseId(application.getFormResponseId())
            .requesterMemberId(applicant.memberId())
            .submittedIp(command.submittedIp())
            .requiredQuestionIds(scope.requiredQuestionIds())
            .allowedQuestionIds(scope.allowedQuestionIds())
            .build());
        application.submit(applicant.memberId(), now);
        return RecruitingApplicationSubmittedV2Info.from(saveApplicationPort.save(application));
    }
}
