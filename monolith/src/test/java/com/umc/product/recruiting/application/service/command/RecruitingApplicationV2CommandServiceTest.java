package com.umc.product.recruiting.application.service.command;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DURING_APPLICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationQuestionScopeUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationEligibility;
import com.umc.product.recruiting.domain.RecruitingApplicationFixtures;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@ExtendWith(MockitoExtension.class)
@DisplayName("리크루팅 V2 지원서 제출 순서")
class RecruitingApplicationV2CommandServiceTest {

    private static final Long NOTICE_ID = 1L;
    private static final Long QUESTION_ID = 30L;

    @Mock
    RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    @Mock
    RecruitingConcurrencyLockService concurrencyLockService;
    @Mock
    GetRecruitingApplicationQuestionScopeUseCase getQuestionScopeUseCase;
    @Mock
    RecruitingApplicationAnswerGuard answerGuard;
    @Mock
    RecruitingApplicationDraftPreparer draftPreparer;
    @Mock
    ManageFormResponseUseCase manageFormResponseUseCase;
    @Mock
    SaveRecruitingApplicationPort saveApplicationPort;

    RecruitingApplicationV2CommandService service;

    private final RecruitingApplicationForm notice = RecruitingApplicationFixtures.publishedNotice(NOTICE_ID, 10L);
    private final RecruitingApplicant applicant = RecruitingApplicationFixtures.applicant(10L);

    @BeforeEach
    void setUp() {
        service = new RecruitingApplicationV2CommandService(
            eligibilityEvaluator,
            concurrencyLockService,
            getQuestionScopeUseCase,
            answerGuard,
            draftPreparer,
            manageFormResponseUseCase,
            saveApplicationPort,
            Clock.fixed(DURING_APPLICATION, ZoneOffset.UTC)
        );
        given(eligibilityEvaluator.getApplicant(APPLICANT_MEMBER_ID)).willReturn(applicant);
        given(eligibilityEvaluator.getTarget(NOTICE_ID, DURING_APPLICATION)).willReturn(notice);
    }

    @Test
    @DisplayName("지원할 수 없는 사유가 있으면 첫 사유로 거절하고 form에 아무것도 쓰지 않는다")
    void rejectsBeforeAnyFormWrite() {
        // given
        given(eligibilityEvaluator.evaluate(notice, applicant, DURING_APPLICATION)).willReturn(eligibility(
            List.of(RecruitingIneligibleReason.APPLICATION_CLOSED, RecruitingIneligibleReason.ACTIVE_IN_GISU),
            null
        ));

        // when & then
        assertThatThrownBy(() -> service.submit(command()))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
        verifyNoInteractions(draftPreparer, manageFormResponseUseCase, saveApplicationPort);
    }

    @Test
    @DisplayName("지원자 락을 잡은 뒤 이력을 판단하고, 요청 시각 하나로 판단하고 제출 시각을 남긴다")
    void locksBeforeEvaluatingAndUsesOneRequestTime() {
        // given
        given(eligibilityEvaluator.evaluate(notice, applicant, DURING_APPLICATION))
            .willReturn(eligibility(List.of(), null));
        given(getQuestionScopeUseCase.getQuestionScope(notice.getId(), ChallengerTrack.WEB_PRODUCT_ENGINEER, null))
            .willReturn(new RecruitingApplicationQuestionScopeInfo(Set.of(QUESTION_ID), Set.of(QUESTION_ID)));
        RecruitingApplication draft = RecruitingApplicationFixtures.application(
            11L,
            notice,
            RecruitingApplicationStatus.DRAFT
        );
        given(draftPreparer.prepare(any(), any(), any(), any())).willReturn(draft);
        given(saveApplicationPort.save(draft)).willReturn(draft);

        // when
        service.submit(command());

        // then
        InOrder inOrder = inOrder(concurrencyLockService, eligibilityEvaluator);
        inOrder.verify(concurrencyLockService)
            .lockNewApplicant(notice.getRound(), APPLICANT_MEMBER_ID, applicant.normalizedEmail());
        inOrder.verify(eligibilityEvaluator).evaluate(notice, applicant, DURING_APPLICATION);
        assertThat(draft.getSubmittedAt()).isEqualTo(DURING_APPLICATION);
    }

    private static RecruitingApplicationEligibility eligibility(
        List<RecruitingIneligibleReason> reasons,
        Long resumableDraftId
    ) {
        return new RecruitingApplicationEligibility(RecruitingApplicationState.NONE, null, reasons, resumableDraftId);
    }

    private static SubmitRecruitingApplicationV2Command command() {
        return SubmitRecruitingApplicationV2Command.builder()
            .memberId(APPLICANT_MEMBER_ID)
            .noticeId(NOTICE_ID)
            .firstChoice(ChallengerTrack.WEB_PRODUCT_ENGINEER)
            .answers(List.of(new SubmitRecruitingApplicationV2Command.Answer(
                QUESTION_ID,
                "답변",
                null,
                null,
                null
            )))
            .submittedIp("127.0.0.1")
            .build();
    }
}
