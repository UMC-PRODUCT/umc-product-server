package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

@DisplayName("발표 시각을 반영한 지원 결과")
class RecruitingApplicantResultTest {

    private static final Instant DOCUMENT_START = Instant.parse("2026-10-14T00:00:00Z");
    private static final Instant DOCUMENT_END = Instant.parse("2026-10-20T15:00:00Z");
    private static final Instant DOCUMENT_RESULT = Instant.parse("2026-10-22T05:00:00Z");
    private static final Instant INTERVIEW_START = Instant.parse("2026-10-24T00:00:00Z");
    private static final Instant INTERVIEW_END = Instant.parse("2026-10-28T15:00:00Z");
    private static final Instant FINAL_RESULT = Instant.parse("2026-10-29T05:00:00Z");

    @ParameterizedTest(name = "{0} · {1} → {2}")
    @CsvSource({
        "SUBMITTED, AT_FINAL_RESULT, PENDING",
        "DOCUMENT_FAILED, BEFORE_DOCUMENT_RESULT, PENDING",
        "DOCUMENT_FAILED, AT_DOCUMENT_RESULT, REJECTED",
        "INTERVIEW_ASSIGNED, BEFORE_DOCUMENT_RESULT, PENDING",
        "INTERVIEW_ASSIGNED, AT_DOCUMENT_RESULT, DOCUMENT_PASSED",
        "INTERVIEW_ASSIGNED, AT_FINAL_RESULT, DOCUMENT_PASSED",
        "INTERVIEW_SKIPPED, AT_DOCUMENT_RESULT, DOCUMENT_PASSED",
        "FINAL_FAILED, BEFORE_DOCUMENT_RESULT, PENDING",
        "FINAL_FAILED, BEFORE_FINAL_RESULT, DOCUMENT_PASSED",
        "FINAL_FAILED, AT_FINAL_RESULT, REJECTED",
        "FINAL_PASSED, BEFORE_DOCUMENT_RESULT, PENDING",
        "FINAL_PASSED, BEFORE_FINAL_RESULT, DOCUMENT_PASSED",
        "FINAL_PASSED, AT_FINAL_RESULT, ACCEPTED"
    })
    @DisplayName("서류 발표부터 서류 통과는 서류합격으로 보이고, 최종 판정은 최종 발표 시각부터 보인다. 발표 시각 정각은 발표 후다")
    void revealsDecisionFromItsPublishTime(
        RecruitingApplicationStatus status,
        Moment moment,
        RecruitingApplicantResult expected
    ) {
        // given
        RecruitingRound round = scheduledRound();

        // when
        RecruitingApplicantResult result = RecruitingApplicantResult.of(status, round, moment.time);

        // then
        assertThat(result).isEqualTo(expected);
    }

    @Test
    @DisplayName("발표 시각이 없는 회차의 판정은 발표 전으로 본다")
    void treatsMissingPublishTimeAsPending() {
        // given
        RecruitingRound round = RecruitingRound.createRegular(RecruitingSeason.create(1L, 10L));

        // when
        RecruitingApplicantResult result = RecruitingApplicantResult.of(
            RecruitingApplicationStatus.DOCUMENT_FAILED,
            round,
            FINAL_RESULT
        );

        // then
        assertThat(result).isEqualTo(RecruitingApplicantResult.PENDING);
    }

    @Test
    @DisplayName("지원자 화면에 나오지 않는 철회 지원서는 결과를 계산하지 않는다")
    void rejectsStatusHiddenFromApplicant() {
        // given
        RecruitingRound round = scheduledRound();
        RecruitingApplicationStatus cancelled = RecruitingApplicationStatus.CANCELLED;

        // when & then
        assertThatThrownBy(() -> RecruitingApplicantResult.of(cancelled, round, FINAL_RESULT))
            .isInstanceOf(RecruitingDomainException.class)
            .extracting("baseCode")
            .isEqualTo(RecruitingErrorCode.RECRUITING_APPLICATION_INVALID_TRANSITION);
    }

    private static RecruitingRound scheduledRound() {
        return RecruitingRound.createRegular(
            RecruitingSeason.create(1L, 10L),
            RecruitingRoundConfiguration.of(
                List.of(ChallengerTrack.PLAN),
                false,
                DOCUMENT_START,
                DOCUMENT_END,
                DOCUMENT_RESULT,
                true,
                INTERVIEW_START,
                INTERVIEW_END,
                FINAL_RESULT,
                null,
                "공고 본문",
                null
            )
        );
    }

    enum Moment {
        BEFORE_DOCUMENT_RESULT(DOCUMENT_RESULT.minusSeconds(1)),
        AT_DOCUMENT_RESULT(DOCUMENT_RESULT),
        BEFORE_FINAL_RESULT(FINAL_RESULT.minusSeconds(1)),
        AT_FINAL_RESULT(FINAL_RESULT);

        private final Instant time;

        Moment(Instant time) {
            this.time = time;
        }
    }
}
