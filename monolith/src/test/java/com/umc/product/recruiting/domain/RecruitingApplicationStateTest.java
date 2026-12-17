package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

@DisplayName("지원자에게 보이는 지원서 상태")
class RecruitingApplicationStateTest {

    @ParameterizedTest(name = "{0} 상태는 지원자에게 {1}")
    @CsvSource({
        "DRAFT, NONE",
        "CANCELLED, NONE",
        "SUBMITTED, SUBMITTED",
        "DOCUMENT_FAILED, SUBMITTED",
        "INTERVIEW_ASSIGNED, SUBMITTED",
        "INTERVIEW_SKIPPED, SUBMITTED",
        "FINAL_PASSED, SUBMITTED",
        "FINAL_FAILED, SUBMITTED"
    })
    @DisplayName("작성 중·철회는 NONE, 제출 뒤 상태는 모두 SUBMITTED로 보인다")
    void mapsStoredStatusToApplicantState(RecruitingApplicationStatus status, RecruitingApplicationState expected) {
        // when
        RecruitingApplicationState state = RecruitingApplicationState.from(status);

        // then
        assertThat(state).isEqualTo(expected);
    }
}
