package com.umc.product.project.application.service.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;

class ProjectQuotaEditPolicyTest {
    private static final Instant NOW = Instant.parse("2026-12-05T03:00:00Z");
    private final ProjectQuotaEditPolicy sut = new ProjectQuotaEditPolicy(new ProjectQuotaEditProperties(null));

    @ParameterizedTest
    @CsvSource({"-1,true", "0,false", "60,false", "61,true", "120,true", "121,false", "200,false",
        "260,false", "261,true", "320,true", "321,false", "400,true", "459,true", "460,false"})
    void 최초배정_선발_랜덤기간만_수정하고_지원기간과_차수사이_종료후는_잠근다(long seconds, boolean allowed) {
        // given
        var rounds = List.of(round(MatchingPhase.FIRST, 0, 60, 120),
            round(MatchingPhase.SECOND, 200, 260, 320), round(MatchingPhase.RANDOM_MATCHING, 400, 460, 460));

        // when & then
        assertThat(sut.evaluate(ChallengerPart.DESIGN, rounds, NOW.plusSeconds(seconds))
            .capability().allowed()).isEqualTo(allowed);
    }

    @Test
    void 개발_지원기간이_디자인의_선발기간을_잠그지_않는다() {
        // given
        var design = round(MatchingPhase.FIRST, -120, -60, 60);
        var developer = ProjectMatchingRound.create("개발", null, MatchingType.PLAN_DEVELOPER, MatchingPhase.FIRST,
            1L, NOW.minusSeconds(60), NOW.plusSeconds(60), NOW.plusSeconds(120), NOW.plusSeconds(600));

        // when & then
        assertThat(sut.evaluate(ChallengerPart.DESIGN, List.of(design, developer), NOW).capability().allowed()).isTrue();
        assertThat(sut.evaluate(ChallengerPart.WEB_PRODUCT_ENGINEER, List.of(design, developer), NOW)
            .capability().allowed()).isFalse();
        assertThat(sut.evaluate(ChallengerPart.PLAN, List.of(design, developer), NOW).capability().allowed()).isFalse();
    }

    @Test
    void 기존_연장설정이_있어도_지원기간은_열리지_않는다() {
        // given
        var extended = new ProjectQuotaEditPolicy(new ProjectQuotaEditProperties(NOW.plusSeconds(999)));

        // when & then
        assertThat(extended.evaluate(ChallengerPart.DESIGN, List.of(round(MatchingPhase.FIRST, -60, 60, 120)), NOW)
            .capability().allowed()).isFalse();
    }

    @Test
    void 자동선발이_끝난_일반차수는_마감전이라도_수정하지_않는다() {
        // given
        var round = round(MatchingPhase.FIRST, -120, -60, 60);
        round.executeAutoDecision(1L);

        // when & then
        assertThat(sut.evaluate(ChallengerPart.DESIGN, List.of(round), NOW).capability().allowed()).isFalse();
        assertThat(sut.evaluate(ChallengerPart.DESIGN, List.of(), NOW).capability().allowed()).isTrue();
    }

    private ProjectMatchingRound round(MatchingPhase phase, long start, long end, long deadline) {
        return ProjectMatchingRound.create("차수", null, MatchingType.PLAN_DESIGN, phase, 1L,
            NOW.plusSeconds(start), NOW.plusSeconds(end), NOW.plusSeconds(deadline), NOW.plusSeconds(deadline + 3600));
    }
}
