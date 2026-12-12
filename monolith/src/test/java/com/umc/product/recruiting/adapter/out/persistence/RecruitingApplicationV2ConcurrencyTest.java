package com.umc.product.recruiting.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.in.command.dto.SubmitRecruitingApplicationV2Command;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationQuestionScopeUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationQuestionScopeInfo;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationAnswerGuard;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationDraftPreparer;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationFormResponseWriter;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationKeyIssuer;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationV2CommandService;
import com.umc.product.recruiting.application.service.command.RecruitingApplicationValidationService;
import com.umc.product.recruiting.application.service.command.RecruitingConcurrencyLockService;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.application.service.query.RecruitingNoticeV2Finder;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingRoundConfiguration;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;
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
    RecruitingApplicationValidationService.class,
    RecruitingNoticeV2Finder.class,
    RecruitingApplicationEligibilityEvaluator.class,
    RecruitingApplicationAnswerGuard.class,
    RecruitingApplicationDraftPreparer.class,
    RecruitingApplicationFormResponseWriter.class,
    RecruitingApplicationV2CommandService.class
})
class RecruitingApplicationV2ConcurrencyTest {

    private static final Long GISU_ID = 93L;
    private static final Long SCHOOL_ID = 103L;
    private static final Long MEMBER_ID = 301L;
    private static final Long QUESTION_ID = 1L;
    private static final String MEMBER_EMAIL = "v2-applicant@example.com";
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
    RecruitingApplicationV2CommandService commandService;
    @Autowired
    PlatformTransactionManager transactionManager;

    @MockitoBean
    GetMemberUseCase getMemberUseCase;
    @MockitoBean
    GetGisuUseCase getGisuUseCase;
    @MockitoBean
    ManageFormResponseUseCase manageFormResponseUseCase;
    @MockitoBean
    GetFormResponseUseCase getFormResponseUseCase;
    @MockitoBean
    GetRecruitingApplicationQuestionScopeUseCase getQuestionScopeUseCase;
    @MockitoBean
    RecruitingApplicationKeyIssuer applicationKeyIssuer;
    @MockitoBean
    GetFileUseCase getFileUseCase;
    @MockitoBean
    Clock clock;

    @Test
    @DisplayName("같은 회원이 같은 공고에 동시에 두 번 제출해도 지원서는 하나이고 다른 요청은 409다")
    void onlyOneConcurrentSubmissionCreatesApplication() throws Exception {
        // given
        Long noticeId = persistOpenNotice();
        given(clock.instant()).willReturn(TEST_NOW);
        given(getMemberUseCase.getById(MEMBER_ID)).willReturn(MemberInfo.builder()
            .id(MEMBER_ID)
            .name("지원자")
            .email(MEMBER_EMAIL)
            .schoolId(SCHOOL_ID)
            .build());
        given(getGisuUseCase.findGisuByDate(TEST_NOW)).willReturn(Optional.of(new GisuInfo(
            GISU_ID,
            13L,
            TEST_NOW.minus(30, ChronoUnit.DAYS),
            TEST_NOW.plus(150, ChronoUnit.DAYS),
            true
        )));
        given(getQuestionScopeUseCase.getQuestionScope(any(), any(), any()))
            .willReturn(new RecruitingApplicationQuestionScopeInfo(Set.of(QUESTION_ID), Set.of(QUESTION_ID)));
        given(applicationKeyIssuer.issue(MEMBER_EMAIL)).willReturn("A1B2C3");
        given(manageFormResponseUseCase.createDraft(any())).willReturn(701L);

        // when
        List<Boolean> outcomes = race(() -> submit(noticeId), () -> submit(noticeId));

        // then
        assertThat(outcomes).containsExactlyInAnyOrder(true, false);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Integer applicationCount = transaction.execute(status ->
            applicationAdapter.listByGisuIdAndApplicant(GISU_ID, MEMBER_ID, MEMBER_EMAIL).size()
        );
        assertThat(applicationCount).isEqualTo(1);
    }

    private boolean submit(Long noticeId) {
        try {
            commandService.submit(SubmitRecruitingApplicationV2Command.builder()
                .memberId(MEMBER_ID)
                .noticeId(noticeId)
                .firstChoice(ChallengerTrack.WEB_PRODUCT_ENGINEER)
                .answers(List.of(new SubmitRecruitingApplicationV2Command.Answer(
                    QUESTION_ID,
                    "답변",
                    null,
                    null,
                    null
                )))
                .submittedIp("127.0.0.1")
                .build());
            return true;
        } catch (RecruitingDomainException exception) {
            assertThat(exception.getBaseCode()).isIn(
                RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS,
                RecruitingErrorCode.RECRUITING_CONCURRENCY_LOCK_TIMEOUT
            );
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

    private Long persistOpenNotice() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        return transaction.execute(status -> {
            RecruitingSeason season = seasonAdapter.save(RecruitingSeason.create(GISU_ID, SCHOOL_ID));
            RecruitingRound round = RecruitingRound.createRegular(season, RecruitingRoundConfiguration.of(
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
            ));
            round.open();
            RecruitingRound saved = roundAdapter.save(round);
            RecruitingApplicationForm form = RecruitingApplicationForm.create(saved, 10_000L + SCHOOL_ID);
            form.publish(saved.getRecruitableTracks());
            formAdapter.save(form);
            return saved.getId();
        });
    }

    @FunctionalInterface
    private interface ThrowingBooleanSupplier {
        boolean getAsBoolean() throws Exception;
    }
}
