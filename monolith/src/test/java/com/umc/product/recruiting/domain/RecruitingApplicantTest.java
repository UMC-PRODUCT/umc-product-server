package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("지원하는 회원")
class RecruitingApplicantTest {

    @Test
    @DisplayName("회원 이름의 앞뒤·가운데 공백 문자를 모두 지워 지원자 이름으로 쓴다")
    void removesAllWhitespaceFromMemberName() {
        // when
        RecruitingApplicant applicant = RecruitingApplicant.of(1L, 10L, " 김 철\t수 ", "applicant@example.com");

        // then
        assertThat(applicant.name()).isEqualTo("김철수");
    }
}
