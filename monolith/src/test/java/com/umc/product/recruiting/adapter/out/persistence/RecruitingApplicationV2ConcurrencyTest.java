package com.umc.product.recruiting.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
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
import com.umc.product.recruiting.application.service.command.RecruitingApplicationV2CommandService;
import com.umc.product.recruiting.application.service.command.RecruitingConcurrencyLockService;
import com.umc.product.recruiting.application.service.query.RecruitingApplicationEligibilityEvaluator;
import com.umc.product.recruiting.application.service.query.RecruitingNoticeV2Finder;
import com.umc.product.recruiting.config.RecruitingSubmissionProperties;
import com.umc.product.recruiting.domain.RecruitingApplication;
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
    RecruitingNoticeV2Finder.class,
    RecruitingApplicationEligibilityEvaluator.class,
    RecruitingApplicationAnswerGuard.class,
    RecruitingApplicationDraftPreparer.class,
    RecruitingApplicationFormResponseWriter.class,
    RecruitingApplicationV2CommandService.class,
    RecruitingApplicationV2ConcurrencyTest.SubmissionPropertiesConfig.class
})
class RecruitingApplicationV2ConcurrencyTest {

    private static final Long QUESTION_ID = 1L;
    private static final Instant TEST_NOW = Instant.parse("2026-07-15T00:00:00Z");
    private static final AtomicLong FORM_RESPONSE_IDS = new AtomicLong(70_000L);

    @Autowired
    RecruitingSeasonPersistenceAdapter seasonAdapter;
    @Autowired
    RecruitingRoundPersistenceAdapter roundAdapter;
    @Autowired
    RecruitingApplicationFormPersistenceAdapter formAdapter;
    @Autowired
    RecruitingApplicationPersistenceAdapter applicationAdapter;
    @Autowired
    RecruitingApplicantLockPersistenceAdapter applicantLockAdapter;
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
    GetFileUseCase getFileUseCase;
    @MockitoBean
    Clock clock;

    @Test
    @DisplayName("같은 회원이 같은 공고에 동시에 10번 제출해도 지원서는 하나이고 나머지는 처리 중이나 이미 지원 409다")
    void onlyOneOfManyConcurrentSubmissionsCreatesApplication() throws Exception {
        // given
        Fixture fixture = new Fixture(93L, 103L, 301L, "v2-burst@example.com");
        Long noticeId = persistOpenNotice(fixture, TEST_NOW.plus(1, ChronoUnit.DAYS));
        stubCollaborators(fixture);
        ConcurrentLinkedQueue<RecruitingErrorCode> rejections = new ConcurrentLinkedQueue<>();

        // when
        List<Boolean> outcomes = race(10, () -> submit(fixture, noticeId, TEST_NOW, rejections));

        // then
        assertThat(outcomes).filteredOn(Boolean::booleanValue).hasSize(1);
        assertThat(rejections).hasSize(9).allSatisfy(code -> assertThat(code).isIn(
            RecruitingErrorCode.RECRUITING_APPLICATION_SUBMISSION_IN_PROGRESS,
            RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS
        ));
        assertThat(applicationCount(fixture)).isEqualTo(1);
    }

    @Test
    @DisplayName("운영진이 같은 기수·회원 락을 쥐고 있으면 거절하지 않고 기다렸다가 도착 시각으로 판정해 저장한다")
    void waitsForApplicantLockAndJudgesByArrivalTime() throws Exception {
        // given
        Fixture fixture = new Fixture(94L, 104L, 302L, "v2-wait@example.com");
        Instant documentEndAt = TEST_NOW.plusSeconds(1);
        Long noticeId = persistOpenNotice(fixture, documentEndAt);
        stubCollaborators(fixture);
        given(clock.instant()).willReturn(documentEndAt.plus(1, ChronoUnit.HOURS));
        CountDownLatch staffLocked = new CountDownLatch(1);
        ExecutorService staff = Executors.newSingleThreadExecutor();
        Future<?> staffWork = staff.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
            status -> {
                applicantLockAdapter.lockByGisuAndApplicant(
                    fixture.gisuId(),
                    fixture.memberId(),
                    List.of(fixture.email())
                );
                staffLocked.countDown();
                sleep(Duration.ofSeconds(2));
            }
        ));

        try {
            staffLocked.await();
            long startedAt = System.nanoTime();

            // when
            boolean submitted = submit(fixture, noticeId, TEST_NOW, new ConcurrentLinkedQueue<>());

            // then
            assertThat(submitted).isTrue();
            assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isGreaterThan(Duration.ofSeconds(1));
            staffWork.get();
        } finally {
            staff.shutdownNow();
        }
        RecruitingApplication application = new TransactionTemplate(transactionManager).execute(status ->
            applicationAdapter.listByGisuIdAndApplicant(fixture.gisuId(), fixture.memberId(), fixture.email())
                .getFirst()
        );
        assertThat(application.getSubmittedAt()).isEqualTo(TEST_NOW);
    }

    @Test
    @DisplayName("앞 제출이 처리 중이면 락을 기다리지 않고 바로 409 RECRUITING-0334로 돌려보낸다")
    void rejectsImmediatelyWhileEarlierSubmissionInProgress() throws Exception {
        // given
        Fixture fixture = new Fixture(95L, 105L, 303L, "v2-in-progress@example.com");
        Long noticeId = persistOpenNotice(fixture, TEST_NOW.plus(1, ChronoUnit.DAYS));
        Long roundId = noticeId;
        stubCollaborators(fixture);
        CountDownLatch earlierLocked = new CountDownLatch(1);
        CountDownLatch rejected = new CountDownLatch(1);
        AtomicBoolean otherMemberLocked = new AtomicBoolean();
        ExecutorService earlier = Executors.newFixedThreadPool(2);
        Future<?> earlierWork = earlier.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
            status -> {
                applicantLockAdapter.tryLockSubmission(roundId, fixture.memberId());
                earlierLocked.countDown();
                awaitQuietly(rejected);
            }
        ));
        ConcurrentLinkedQueue<RecruitingErrorCode> rejections = new ConcurrentLinkedQueue<>();

        try {
            earlierLocked.await();
            long startedAt = System.nanoTime();

            // when
            boolean submitted = submit(fixture, noticeId, TEST_NOW, rejections);

            // then
            assertThat(submitted).isFalse();
            assertThat(rejections).containsExactly(RecruitingErrorCode.RECRUITING_APPLICATION_SUBMISSION_IN_PROGRESS);
            assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(Duration.ofSeconds(1));
            earlier.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                otherMemberLocked.set(applicantLockAdapter.tryLockSubmission(roundId, fixture.memberId() + 1))
            )).get();
            assertThat(otherMemberLocked).isTrue();
        } finally {
            rejected.countDown();
            earlierWork.get();
            earlier.shutdownNow();
        }
        assertThat(applicationCount(fixture)).isZero();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void stubCollaborators(Fixture fixture) {
        given(getMemberUseCase.getById(fixture.memberId())).willReturn(MemberInfo.builder()
            .id(fixture.memberId())
            .name("지원자")
            .email(fixture.email())
            .schoolId(fixture.schoolId())
            .build());
        given(getGisuUseCase.findGisuByDate(TEST_NOW)).willReturn(Optional.of(new GisuInfo(
            fixture.gisuId(),
            13L,
            TEST_NOW.minus(30, ChronoUnit.DAYS),
            TEST_NOW.plus(150, ChronoUnit.DAYS),
            true
        )));
        given(getQuestionScopeUseCase.getQuestionScope(any(), any(), any()))
            .willReturn(new RecruitingApplicationQuestionScopeInfo(Set.of(QUESTION_ID), Set.of(QUESTION_ID)));
        given(manageFormResponseUseCase.createDraft(any()))
            .willAnswer(invocation -> FORM_RESPONSE_IDS.incrementAndGet());
    }

    private boolean submit(
        Fixture fixture,
        Long noticeId,
        Instant arrivedAt,
        ConcurrentLinkedQueue<RecruitingErrorCode> rejections
    ) {
        try {
            commandService.submit(SubmitRecruitingApplicationV2Command.builder()
                .memberId(fixture.memberId())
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
                .arrivedAt(arrivedAt)
                .build());
            return true;
        } catch (RecruitingDomainException exception) {
            rejections.add((RecruitingErrorCode) exception.getBaseCode());
            return false;
        }
    }

    private int applicationCount(Fixture fixture) {
        return new TransactionTemplate(transactionManager).execute(status ->
            applicationAdapter.listByGisuIdAndApplicant(fixture.gisuId(), fixture.memberId(), fixture.email()).size()
        );
    }

    private List<Boolean> race(int count, ThrowingBooleanSupplier action) throws Exception {
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> awaitAndRun(ready, start, action)));
            }
            ready.await();
            start.countDown();
            List<Boolean> outcomes = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                outcomes.add(future.get());
            }
            return outcomes;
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

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private Long persistOpenNotice(Fixture fixture, Instant documentEndAt) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        return transaction.execute(status -> {
            RecruitingSeason season = seasonAdapter.save(RecruitingSeason.create(fixture.gisuId(), fixture.schoolId()));
            RecruitingRound round = RecruitingRound.createRegular(season, RecruitingRoundConfiguration.of(
                List.of(ChallengerTrack.WEB_PRODUCT_ENGINEER),
                false,
                TEST_NOW.minus(1, ChronoUnit.DAYS),
                documentEndAt,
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
            RecruitingApplicationForm form = RecruitingApplicationForm.create(saved, 10_000L + fixture.schoolId());
            form.publish(saved.getRecruitableTracks());
            formAdapter.save(form);
            return saved.getId();
        });
    }

    @FunctionalInterface
    private interface ThrowingBooleanSupplier {
        boolean getAsBoolean() throws Exception;
    }

    private record Fixture(Long gisuId, Long schoolId, Long memberId, String email) {
    }

    @TestConfiguration
    static class SubmissionPropertiesConfig {

        @Bean
        RecruitingSubmissionProperties recruitingSubmissionProperties() {
            return new RecruitingSubmissionProperties(Duration.ofSeconds(30), Duration.ofSeconds(10));
        }
    }
}
