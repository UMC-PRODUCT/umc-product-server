package com.umc.product.recruiting.application.service.command;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.APPLICANT_MEMBER_ID;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DURING_APPLICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationQuestionScopeUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.application.port.out.SaveRecruitingApplicationPort;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.config.RecruitingSubmissionProperties;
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
    private static final Instant CLIENT_REQUESTED_AT = DURING_APPLICATION.minusMillis(400);
    private static final RecruitingSubmissionProperties PROPERTIES =
        new RecruitingSubmissionProperties(Duration.ofSeconds(30), Duration.ofSeconds(10));

    @Mock
    RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    @Mock
    RecruitingConcurrencyLockService concurrencyLockService;
    @Mock
    GetRecruitingApplicationQuestionScopeUseCase getQuestionScopeUseCase;
    @Mock
    RecruitingApplicationAnswerGuard answerGuard;
    @Mock
    RecruitingApplicationFormResponseWriter formResponseWriter;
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
            formResponseWriter,
            saveApplicationPort,
            PROPERTIES
        );
        given(eligibilityEvaluator.getApplicant(APPLICANT_MEMBER_ID)).willReturn(applicant);
        given(eligibilityEvaluator.getTarget(NOTICE_ID, DURING_APPLICATION)).willReturn(notice);
    }

    @Test
    @DisplayName("지원할 수 없는 사유가 있으면 첫 사유로 거절하고 form에 아무것도 쓰지 않는다")
    void rejectsBeforeAnyFormWrite() {
        // given
        given(eligibilityEvaluator.evaluate(notice, applicant, DURING_APPLICATION, PROPERTIES.closingGrace()))
            .willReturn(eligibility(
            List.of(RecruitingIneligibleReason.APPLICATION_CLOSED, RecruitingIneligibleReason.ACTIVE_IN_GISU)
        ));

        // when & then
        assertThatThrownBy(() -> service.submit(command()))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED);
        verifyNoInteractions(formResponseWriter, saveApplicationPort);
    }

    @Test
    @DisplayName("지원자 락을 잡은 뒤 유예를 넣어 이력을 판단하고, 도착 시각을 제출 시각으로, 누른 시각은 따로 남긴다")
    void locksBeforeEvaluatingAndUsesArrivalTime() {
        // given
        given(eligibilityEvaluator.evaluate(notice, applicant, DURING_APPLICATION, PROPERTIES.closingGrace()))
            .willReturn(eligibility(List.of()));
        given(getQuestionScopeUseCase.getQuestionScope(notice.getId(), ChallengerTrack.WEB_PRODUCT_ENGINEER, null))
            .willReturn(new RecruitingApplicationQuestionScopeInfo(Set.of(QUESTION_ID), Set.of(QUESTION_ID)));
        given(formResponseWriter.createDraft(notice.getFormId(), APPLICANT_MEMBER_ID)).willReturn(77L);
        given(saveApplicationPort.saveNew(any())).willAnswer(invocation -> invocation.getArgument(0));

        // when
        service.submit(command());

        // then
        InOrder inOrder = inOrder(concurrencyLockService, eligibilityEvaluator);
        inOrder.verify(concurrencyLockService).lockNewApplicant(
            notice.getRound(),
            APPLICANT_MEMBER_ID,
            applicant.normalizedEmail(),
            PROPERTIES.applicantLockTimeout()
        );
        inOrder.verify(eligibilityEvaluator)
            .evaluate(notice, applicant, DURING_APPLICATION, PROPERTIES.closingGrace());
        ArgumentCaptor<RecruitingApplication> saved = ArgumentCaptor.forClass(RecruitingApplication.class);
        then(saveApplicationPort).should().saveNew(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(RecruitingApplicationStatus.SUBMITTED);
        assertThat(saved.getValue().getFormResponseId()).isEqualTo(77L);
        assertThat(saved.getValue().getSubmittedAt()).isEqualTo(DURING_APPLICATION);
        assertThat(saved.getValue().getClientRequestedAt()).isEqualTo(CLIENT_REQUESTED_AT);
    }

    private static RecruitingApplicationEligibility eligibility(List<RecruitingIneligibleReason> reasons) {
        return new RecruitingApplicationEligibility(RecruitingApplicationState.NONE, null, reasons);
    }

    private static SubmitRecruitingApplicationV2Command command() {
        return SubmitRecruitingApplicationV2Command.builder()
            .memberId(APPLICANT_MEMBER_ID)
            .noticeId(NOTICE_ID)
            .firstChoice(ChallengerTrack.WEB_PRODUCT_ENGINEER)
            .arrivedAt(DURING_APPLICATION)
            .clientRequestedAt(CLIENT_REQUESTED_AT)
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
