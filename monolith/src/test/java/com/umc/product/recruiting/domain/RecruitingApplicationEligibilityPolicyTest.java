package com.umc.product.recruiting.domain;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DOCUMENT_END;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DOCUMENT_RESULT;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DURING_APPLICATION;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.FINAL_RESULT;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.applicant;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.application;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.publishedNotice;
import static com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason.ACTIVE_IN_GISU;
import static com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason.ACTIVE_IN_OTHER_SCHOOL;
import static com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason.ALREADY_APPLIED;
import static com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason.APPLICATION_CLOSED;
import static com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason.NOT_MY_SCHOOL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@DisplayName("지원 가능 여부 판단 정책")
class RecruitingApplicationEligibilityPolicyTest {

    private static final Long MY_SCHOOL = 10L;
    private static final Long OTHER_SCHOOL = 20L;
    private static final Duration CLOSING_GRACE = Duration.ofSeconds(30);

    private final RecruitingApplicationForm notice = publishedNotice(1L, MY_SCHOOL);
    private final RecruitingApplicationForm otherRoundOfMySchool = publishedNotice(2L, MY_SCHOOL);
    private final RecruitingApplicationForm otherSchoolNotice = publishedNotice(3L, OTHER_SCHOOL);

    @Test
    @DisplayName("같은 기수에 지원서가 없으면 지원할 수 있다")
    void canApplyWithoutApplications() {
        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(), DURING_APPLICATION);

        assertThat(eligibility.canApply()).isTrue();
        assertThat(eligibility.state()).isEqualTo(RecruitingApplicationState.NONE);
        assertThat(eligibility.applicationId()).isNull();
    }

    @Test
    @DisplayName("접수 종료 시각부터는 APPLICATION_CLOSED다")
    void closedAtDocumentEnd() {
        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(), DOCUMENT_END);

        assertThat(eligibility.reasons()).containsExactly(APPLICATION_CLOSED);
    }

    @Test
    @DisplayName("이 공고에 제출한 지원서가 있으면 SUBMITTED와 그 ID, ALREADY_APPLIED다")
    void submittedInSameRound() {
        RecruitingApplication submitted = application(11L, notice, RecruitingApplicationStatus.SUBMITTED);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(submitted), DURING_APPLICATION);

        assertThat(eligibility.state()).isEqualTo(RecruitingApplicationState.SUBMITTED);
        assertThat(eligibility.applicationId()).isEqualTo(11L);
        assertThat(eligibility.reasons()).containsExactly(ALREADY_APPLIED);
    }

    @Test
    @DisplayName("이 공고에 철회한 지원서가 있으면 NONE이지만 ALREADY_APPLIED다")
    void cancelledInSameRound() {
        RecruitingApplication cancelled = application(11L, notice, RecruitingApplicationStatus.CANCELLED);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(cancelled), DURING_APPLICATION);

        assertThat(eligibility.state()).isEqualTo(RecruitingApplicationState.NONE);
        assertThat(eligibility.applicationId()).isNull();
        assertThat(eligibility.reasons()).containsExactly(ALREADY_APPLIED);
    }

    @Test
    @DisplayName("같은 기수 다른 학교에 제출한 지원서가 있으면 ACTIVE_IN_OTHER_SCHOOL과 ACTIVE_IN_GISU다")
    void blockingInOtherSchool() {
        RecruitingApplication submitted = application(12L, otherSchoolNotice, RecruitingApplicationStatus.SUBMITTED);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(submitted), DURING_APPLICATION);

        assertThat(eligibility.state()).isEqualTo(RecruitingApplicationState.NONE);
        assertThat(eligibility.reasons()).containsExactly(ACTIVE_IN_OTHER_SCHOOL, ACTIVE_IN_GISU);
    }

    @Test
    @DisplayName("같은 학교 다른 회차에 제출한 지원서가 있으면 ACTIVE_IN_GISU다")
    void blockingInOtherRoundOfMySchool() {
        RecruitingApplication passed = application(12L, otherRoundOfMySchool, RecruitingApplicationStatus.FINAL_PASSED);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(passed), DURING_APPLICATION);

        assertThat(eligibility.reasons()).containsExactly(ACTIVE_IN_GISU);
    }

    @ParameterizedTest(name = "{0} · {1}")
    @CsvSource({
        "SUBMITTED, DURING_APPLICATION",
        "INTERVIEW_ASSIGNED, AT_DOCUMENT_RESULT",
        "INTERVIEW_SKIPPED, AT_DOCUMENT_RESULT",
        "DOCUMENT_FAILED, BEFORE_DOCUMENT_RESULT",
        "DOCUMENT_FAILED, AT_DOCUMENT_RESULT",
        "FINAL_FAILED, AT_FINAL_RESULT",
        "FINAL_PASSED, AT_FINAL_RESULT"
    })
    @DisplayName("같은 기수 다른 회차에 제출한 지원서는 결과와 발표 시각에 상관없이 막는다")
    void submittedInOtherRoundBlocksRegardlessOfResult(RecruitingApplicationStatus status, Moment moment) {
        RecruitingApplication submitted = application(12L, otherRoundOfMySchool, status);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(submitted), moment.time);

        assertThat(eligibility.reasons()).contains(ACTIVE_IN_GISU);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = RecruitingApplicationStatus.class, names = {"DRAFT", "CANCELLED"})
    @DisplayName("같은 기수 다른 회차의 작성 중·철회 지원서는 막지 않는다")
    void unsubmittedInOtherRoundDoesNotBlock(RecruitingApplicationStatus status) {
        RecruitingApplication unsubmitted = application(12L, otherRoundOfMySchool, status);

        RecruitingApplicationEligibility eligibility = evaluate(notice, List.of(unsubmitted), DURING_APPLICATION);

        assertThat(eligibility.canApply()).isTrue();
    }

    @ParameterizedTest(name = "접수 종료 시각 + {0}ms")
    @ValueSource(longs = {-1, 0, 29_999})
    @DisplayName("제출은 접수 종료 시각 뒤 유예 30초 안에 도착하면 받는다")
    void acceptsWithinClosingGrace(long millisAfterEnd) {
        RecruitingApplicationEligibility eligibility = RecruitingApplicationEligibilityPolicy.evaluate(
            notice,
            applicant(MY_SCHOOL),
            List.of(),
            DOCUMENT_END.plusMillis(millisAfterEnd),
            CLOSING_GRACE
        );

        assertThat(eligibility.canApply()).isTrue();
    }

    @Test
    @DisplayName("제출도 접수 종료 시각 + 30초부터는 APPLICATION_CLOSED다")
    void closedAtEndOfClosingGrace() {
        RecruitingApplicationEligibility eligibility = RecruitingApplicationEligibilityPolicy.evaluate(
            notice,
            applicant(MY_SCHOOL),
            List.of(),
            DOCUMENT_END.plus(CLOSING_GRACE),
            CLOSING_GRACE
        );

        assertThat(eligibility.reasons()).containsExactly(APPLICATION_CLOSED);
    }

    @Test
    @DisplayName("저장된 지원자가 마감 뒤 다시 내면 마감이 아니라 이미 지원으로 거절한다")
    void alreadyAppliedComesBeforeClosed() {
        RecruitingApplication submitted = application(11L, notice, RecruitingApplicationStatus.SUBMITTED);

        RecruitingApplicationEligibility eligibility = RecruitingApplicationEligibilityPolicy.evaluate(
            notice,
            applicant(MY_SCHOOL),
            List.of(submitted),
            DOCUMENT_END.plus(CLOSING_GRACE).plusSeconds(1),
            CLOSING_GRACE
        );

        assertThat(eligibility.reasons()).containsExactly(ALREADY_APPLIED, APPLICATION_CLOSED);
        assertThatThrownBy(eligibility::requireApplicable)
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("제출은 모은 사유 중 첫 사유의 오류 코드로 거절한다")
    void requireApplicableThrowsFirstReason() {
        RecruitingApplicationEligibility eligibility = evaluate(otherSchoolNotice, List.of(), DOCUMENT_END);

        assertThat(eligibility.reasons()).containsExactly(NOT_MY_SCHOOL, APPLICATION_CLOSED);
        assertThatThrownBy(eligibility::requireApplicable)
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_MY_SCHOOL);
    }

    private RecruitingApplicationEligibility evaluate(
        RecruitingApplicationForm target,
        List<RecruitingApplication> applicationsInGisu,
        Instant now
    ) {
        return RecruitingApplicationEligibilityPolicy.evaluate(
            target,
            applicant(MY_SCHOOL),
            applicationsInGisu,
            now,
            Duration.ZERO
        );
    }

    enum Moment {
        DURING_APPLICATION(RecruitingApplicationFixtures.DURING_APPLICATION),
        BEFORE_DOCUMENT_RESULT(DOCUMENT_RESULT.minusSeconds(1)),
        AT_DOCUMENT_RESULT(DOCUMENT_RESULT),
        AT_FINAL_RESULT(FINAL_RESULT);

        private final Instant time;

        Moment(Instant time) {
            this.time = time;
        }
    }
}
