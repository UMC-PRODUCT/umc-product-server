package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.common.domain.enums.ChallengerTrack;

@DisplayName("RecruitingRound 마감 판정과 표시 순서")
class RecruitingRoundClosedAndOrderTest {

    private static final Instant DOCUMENT_START = Instant.parse("2026-08-01T00:00:00Z");
    private static final Instant DOCUMENT_END = Instant.parse("2026-08-08T00:00:00Z");

    @Test
    @DisplayName("회차 상태가 CLOSED면 접수 기간 안이어도 마감이다")
    void closedStatusIsClosed() {
        RecruitingRound round = openRound();
        round.close();

        assertThat(round.isClosedAt(DOCUMENT_START)).isTrue();
    }

    @Test
    @DisplayName("서류 접수 종료 시각부터 마감이다(종료 시각 포함)")
    void documentEndIsClosedInclusive() {
        RecruitingRound round = openRound();

        assertThat(round.isClosedAt(DOCUMENT_END.minusNanos(1))).isFalse();
        assertThat(round.isClosedAt(DOCUMENT_END)).isTrue();
        assertThat(round.isClosedAt(DOCUMENT_END.plusSeconds(1))).isTrue();
    }

    @Test
    @DisplayName("접수 기간 전·중에는 마감이 아니다")
    void beforeAndDuringWindowIsNotClosed() {
        RecruitingRound round = openRound();

        assertThat(round.isClosedAt(DOCUMENT_START.minusSeconds(1))).isFalse();
        assertThat(round.isClosedAt(DOCUMENT_START)).isFalse();
    }

    @Test
    @DisplayName("서류 접수 종료 시각이 없고 CLOSED도 아니면 마감이 아니다")
    void withoutDocumentEndIsNotClosed() {
        RecruitingRound round = RecruitingRound.createRegular(RecruitingSeason.create(1L, 10L));

        assertThat(round.isClosedAt(DOCUMENT_END)).isFalse();
    }

    @Test
    @DisplayName("표시 순서는 정규 모집이 먼저고, 추가 모집은 차수 번호 순이며, 같으면 ID 순이다")
    void displayOrderRegularFirstThenRoundNoThenId() {
        RecruitingSeason season = RecruitingSeason.create(1L, 10L);
        RecruitingRound additional2 = withId(RecruitingRound.createAdditional(season, 2), 1L);
        RecruitingRound additional1 = withId(RecruitingRound.createAdditional(season, 1), 2L);
        RecruitingRound regular = withId(RecruitingRound.createRegular(season), 3L);
        RecruitingRound additional1Later = withId(RecruitingRound.createAdditional(season, 1), 4L);

        List<RecruitingRound> sorted = List.of(additional1Later, additional2, regular, additional1).stream()
            .sorted(RecruitingRound.DISPLAY_ORDER)
            .toList();

        assertThat(sorted).containsExactly(regular, additional1, additional1Later, additional2);
    }

    private RecruitingRound openRound() {
        RecruitingRound round = RecruitingRound.createRegular(RecruitingSeason.create(1L, 10L),
            RecruitingRoundConfiguration.of(
                List.of(ChallengerTrack.PLAN),
                false,
                DOCUMENT_START,
                DOCUMENT_END,
                Instant.parse("2026-08-10T00:00:00Z"),
                false,
                null,
                null,
                Instant.parse("2026-08-16T00:00:00Z"),
                null,
                null,
                null
            ));
        round.open();
        return round;
    }

    private RecruitingRound withId(RecruitingRound round, Long id) {
        ReflectionTestUtils.setField(round, "id", id);
        return round;
    }
}
