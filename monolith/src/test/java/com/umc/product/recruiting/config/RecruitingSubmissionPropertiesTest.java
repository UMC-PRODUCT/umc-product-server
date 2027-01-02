package com.umc.product.recruiting.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("지원서 제출 설정")
class RecruitingSubmissionPropertiesTest {

    @Test
    @DisplayName("유예 0~10분, 락 대기 1ms~30초 안이면 받는다")
    void acceptsValuesInRange() {
        assertThatCode(() -> new RecruitingSubmissionProperties(Duration.ZERO, Duration.ofMillis(1)))
            .doesNotThrowAnyException();
        assertThatCode(() -> new RecruitingSubmissionProperties(Duration.ofMinutes(10), Duration.ofSeconds(30)))
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("락 대기 0은 PostgreSQL에서 무제한 대기라 부팅을 막는다")
    void rejectsZeroLockTimeout() {
        assertThatThrownBy(() -> new RecruitingSubmissionProperties(Duration.ofSeconds(30), Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("applicant-lock-timeout");
    }

    @Test
    @DisplayName("빠졌거나 음수거나 상한을 넘으면 부팅을 막는다")
    void rejectsMissingNegativeOrTooLarge() {
        assertThatThrownBy(() -> new RecruitingSubmissionProperties(null, Duration.ofSeconds(10)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecruitingSubmissionProperties(Duration.ofSeconds(-1), Duration.ofSeconds(10)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecruitingSubmissionProperties(Duration.ofMinutes(11), Duration.ofSeconds(10)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RecruitingSubmissionProperties(Duration.ofSeconds(30), Duration.ofSeconds(31)))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
