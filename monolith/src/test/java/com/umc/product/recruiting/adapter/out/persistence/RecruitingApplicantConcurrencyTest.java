package com.umc.product.recruiting.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.umc.product.authorization.application.port.in.query.GetChallengerRoleUseCase;
import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.recruiting.application.port.in.command.dto.DecideRecruitingFinalCommand;
import com.umc.product.recruiting.application.port.in.command.dto.RecruitingDecisionStatus;
import com.umc.product.recruiting.application.port.out.SaveRecruitingDecisionHistoryPort;
import com.umc.product.recruiting.application.service.command.RecruitingConcurrencyLockService;
import com.umc.product.recruiting.application.service.command.RecruitingDecisionCommandService;
import com.umc.product.recruiting.application.service.command.RecruitingDecisionHistoryRecorder;
import com.umc.product.recruiting.application.service.command.RecruitingInterviewAvailabilityRequestCoordinator;
import com.umc.product.recruiting.domain.RecruitingApplicantEmail;
import com.umc.product.recruiting.domain.RecruitingApplicantProfile;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;
import com.umc.product.support.PersistenceAdapterTest;

@PersistenceAdapterTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
    RecruitingSeasonPersistenceAdapter.class,
    RecruitingRoundPersistenceAdapter.class,
    RecruitingApplicationFormPersistenceAdapter.class,
    RecruitingApplicationPersistenceAdapter.class,
    RecruitingApplicationQueryRepository.class,
    RecruitingApplicantLockPersistenceAdapter.class,
    RecruitingConcurrencyLockService.class,
    RecruitingDecisionCommandService.class,
    RecruitingDecisionHistoryRecorder.class
})
class RecruitingApplicantConcurrencyTest {

    private static final Long DECISION_GISU_ID = 92L;
    private static final Long APPLICANT_MEMBER_ID = 201L;
    private static final Long DECIDER_MEMBER_ID = 999L;
    private static final String APPLICANT_EMAIL = "same-applicant@example.com";
    private static final Instant TEST_NOW = Instant.parse("2026-07-15T00:00:00Z");

    @Autowired
    RecruitingSeasonPersistenceAdapter seasonAdapter;
    @Autowired
    RecruitingRoundPersistenceAdapter roundAdapter;
    @Autowired
    RecruitingApplicationFormPersistenceAdapter formAdapter;
    @Autowired
    RecruitingApplicationPersistenceAdapter applicationAdapter;
    @Autowired
    RecruitingDecisionCommandService decisionCommandService;
    @Autowired
    PlatformTransactionManager transactionManager;

    @MockitoBean
    GetChallengerRoleUseCase getChallengerRoleUseCase;
    @MockitoBean
    GetMemberUseCase getMemberUseCase;
    @MockitoBean
    GetSchoolUseCase getSchoolUseCase;
    @MockitoBean
    SaveRecruitingDecisionHistoryPort saveDecisionHistoryPort;
    @MockitoBean
    RecruitingInterviewAvailabilityRequestCoordinator availabilityRequestCoordinator;

    @Test
    @DisplayName("같은 기수 지원자를 다른 학교에서 동시에 최종 합격시켜도 하나만 성공한다")
    void onlyOneConcurrentFinalPassAcrossSchoolsSucceeds() throws Exception {
        DecisionFixture fixture = persistDecisionFixture();
        given(getChallengerRoleUseCase.isCentralCoreInGisu(DECIDER_MEMBER_ID, DECISION_GISU_ID))
            .willReturn(true);
        given(getChallengerRoleUseCase.listByMemberIdAndGisuId(DECIDER_MEMBER_ID, DECISION_GISU_ID))
            .willReturn(List.of());
        given(getMemberUseCase.getById(DECIDER_MEMBER_ID)).willReturn(MemberInfo.builder()
            .id(DECIDER_MEMBER_ID)
            .name("판정자")
            .nickname("판정자")
            .build());

        List<Boolean> outcomes = race(
            () -> decideFinal(fixture.firstApplicationId()),
            () -> decideFinal(fixture.secondApplicationId())
        );

        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
        assertThat(applicationStatuses(fixture)).containsExactlyInAnyOrder(
            RecruitingApplicationStatus.FINAL_PASSED,
            RecruitingApplicationStatus.INTERVIEW_SKIPPED
        );
    }

    private boolean decideFinal(Long applicationId) {
        try {
            decisionCommandService.decideFinal(DecideRecruitingFinalCommand.builder()
                .applicationId(applicationId)
                .decision(RecruitingDecisionStatus.PASS)
                .acceptedTrack(ChallengerTrack.WEB_PRODUCT_ENGINEER)
                .decidedByMemberId(DECIDER_MEMBER_ID)
                .reason("최종 합격")
                .build());
            return true;
        } catch (RecruitingDomainException exception) {
            assertThat(exception.getBaseCode())
                .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_FINAL_PASS_ALREADY_EXISTS);
            return false;
        }
    }

    private List<Boolean> race(ThrowingBooleanSupplier first, ThrowingBooleanSupplier second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> firstFuture = executor.submit(() -> awaitAndRun(ready, start, first));
            Future<Boolean> secondFuture = executor.submit(() -> awaitAndRun(ready, start, second));
            ready.await();
            start.countDown();
            return List.of(firstFuture.get(), secondFuture.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean awaitAndRun(
        CountDownLatch ready,
        CountDownLatch start,
        ThrowingBooleanSupplier action
    ) throws Exception {
        ready.countDown();
        start.await();
        return action.getAsBoolean();
    }

    private DecisionFixture persistDecisionFixture() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        return transaction.execute(status -> {
            RecruitingApplication first = persistDocumentPassedApplication(101L, 801L, "G7H8I9");
            RecruitingApplication second = persistDocumentPassedApplication(102L, 802L, "J1K2L3");
            return new DecisionFixture(first.getId(), second.getId());
        });
    }

    private RecruitingApplicationForm persistOpenForm(Long gisuId, Long schoolId) {
        RecruitingSeason season = RecruitingSeason.create(gisuId, schoolId);
        seasonAdapter.save(season);
        RecruitingRound round = RecruitingRound.createRegular(season, openConfiguration());
        round.open();
        roundAdapter.save(round);
        RecruitingApplicationForm form = RecruitingApplicationForm.create(round, 10_000L + schoolId);
        form.publish(form.getRound().getRecruitableTracks());
        return formAdapter.save(form);
    }

    private RecruitingApplication persistDocumentPassedApplication(
        Long schoolId,
        Long formResponseId,
        String applicationKey
    ) {
        RecruitingApplicationForm form = persistOpenForm(DECISION_GISU_ID, schoolId);
        RecruitingApplication application = RecruitingApplication.createMemberDraft(
            form,
            formResponseId,
            APPLICANT_MEMBER_ID,
            RecruitingApplicantProfile.create(
                form.getRound(),
                "지원자",
                RecruitingApplicantEmail.from(APPLICANT_EMAIL),
                ChallengerTrack.WEB_PRODUCT_ENGINEER,
                null
            ),
            applicationKey
        );
        application.submit(APPLICANT_MEMBER_ID);
        application.skipInterview(DECIDER_MEMBER_ID, "면접 미진행");
        return applicationAdapter.save(application);
    }

    private RecruitingRoundConfiguration openConfiguration() {
        return RecruitingRoundConfiguration.of(
            List.of(ChallengerTrack.WEB_PRODUCT_ENGINEER),
            false,
            TEST_NOW.minus(1, ChronoUnit.DAYS),
            TEST_NOW.plus(1, ChronoUnit.DAYS),
            TEST_NOW.plus(2, ChronoUnit.DAYS),
            false,
            null,
            null,
            TEST_NOW.plus(3, ChronoUnit.DAYS),
            null,
            null,
            null
        );
    }

    private List<RecruitingApplicationStatus> applicationStatuses(DecisionFixture fixture) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        return transaction.execute(status -> List.of(
            applicationAdapter.getById(fixture.firstApplicationId()).getStatus(),
            applicationAdapter.getById(fixture.secondApplicationId()).getStatus()
        ));
    }

    @FunctionalInterface
    private interface ThrowingBooleanSupplier {
        boolean getAsBoolean() throws Exception;
    }

    private record DecisionFixture(Long firstApplicationId, Long secondApplicationId) {
    }
}
