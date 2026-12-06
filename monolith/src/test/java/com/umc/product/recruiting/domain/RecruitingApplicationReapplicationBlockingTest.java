package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;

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
        boolean blocked = !RecruitingApplicationLifecyclePolicy.allowsReapplication(status);

        // then
        assertThat(blocked).isEqualTo(blocks);
    }
}
