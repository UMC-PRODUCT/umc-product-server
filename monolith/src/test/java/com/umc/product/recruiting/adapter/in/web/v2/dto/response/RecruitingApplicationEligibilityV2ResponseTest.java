package com.umc.product.recruiting.adapter.in.web.v2.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;

@DisplayName("지원 가능 여부 응답의 사유 설명")
class RecruitingApplicationEligibilityV2ResponseTest {

    @ParameterizedTest
    @EnumSource(RecruitingIneligibleReason.class)
    @DisplayName("사유마다 제출 때 나는 오류 코드와 메시지를 표의 같은 행에 적는다")
    void describesSubmitErrorOfEachReason(RecruitingIneligibleReason reason) {
        String row = RecruitingApplicationEligibilityV2Response.REASONS_DESCRIPTION.lines()
            .filter(line -> line.contains("| `" + reason.name() + "` |"))
            .findFirst()
            .orElseThrow();

        assertThat(row)
            .startsWith("| " + (reason.ordinal() + 1) + " |")
            .contains("| `" + reason.getErrorCode().getCode() + "` |")
            .contains("| " + reason.getErrorCode().getMessage() + " |");
    }
}
