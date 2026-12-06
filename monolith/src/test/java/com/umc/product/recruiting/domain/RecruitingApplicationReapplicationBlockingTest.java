package com.umc.product.recruiting.domain;

import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DOCUMENT_END;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.DOCUMENT_RESULT;
import static com.umc.product.recruiting.domain.RecruitingApplicationFixtures.FINAL_RESULT;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

@DisplayName("지원서 상태별 재지원 차단")
class RecruitingApplicationReapplicationBlockingTest {

    @ParameterizedTest(name = "{0} 상태면 재지원 차단 {1}")
    @CsvSource({
        "DRAFT, true",
        "SUBMITTED, true",
        "INTERVIEW_ASSIGNED, true",
        "INTERVIEW_SKIPPED, true",
        "FINAL_PASSED, true",
        "DOCUMENT_FAILED, false",
        "FINAL_FAILED, false",
        "CANCELLED, false"
    })
    @DisplayName("작성 중·진행 중·합격 상태만 같은 기수 재지원을 막는다")
    void blocksOnlyDraftInProgressAndPassedStatuses(RecruitingApplicationStatus status, boolean blocks) {
        // when
        boolean blocked = status.blocksReapplication();

        // then
        assertThat(blocked).isEqualTo(blocks);
    }

    @ParameterizedTest(name = "{0} · {1} → 차단 {2}")
    @CsvSource({
        "DRAFT, DURING_APPLICATION, true",
        "DRAFT, AT_DOCUMENT_END, false",
        "DOCUMENT_FAILED, BEFORE_DOCUMENT_RESULT, true",
        "FINAL_PASSED, AT_FINAL_RESULT, true",
        "FINAL_FAILED, AT_DOCUMENT_RESULT, true",
        "FINAL_FAILED, AT_FINAL_RESULT, false"
    })
    @DisplayName("불합격은 발표 전까지 막고, 접수가 끝난 회차의 작성 중 지원서는 막지 않는다")
    void blocksByPublishTimeAndClosedDraft(RecruitingApplicationStatus status, Moment moment, boolean blocks) {
        // given
        RecruitingApplication application = RecruitingApplicationFixtures.application(
            1L,
            RecruitingApplicationFixtures.publishedNotice(1L, 10L),
            status
        );

        // when
        boolean blocked = application.blocksReapplicationAt(moment.time);

        // then
        assertThat(blocked).isEqualTo(blocks);
    }

    enum Moment {
        DURING_APPLICATION(RecruitingApplicationFixtures.DURING_APPLICATION),
        AT_DOCUMENT_END(DOCUMENT_END),
        BEFORE_DOCUMENT_RESULT(DOCUMENT_RESULT.minusSeconds(1)),
        AT_DOCUMENT_RESULT(DOCUMENT_RESULT),
        AT_FINAL_RESULT(FINAL_RESULT);

        private final Instant time;

        Moment(Instant time) {
            this.time = time;
        }
    }
}
