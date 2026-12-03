package com.umc.product.test.domain.rehearsal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.domain.rehearsal.RoundBoard.BlockedReason;
import com.umc.product.test.domain.rehearsal.RoundBoard.Round;
import com.umc.product.test.domain.rehearsal.RoundBoard.Row;

class RoundBoardTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final Duration BUFFER = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);

    @Test
    @DisplayName("지부는 ID 순, 유형은 개발 매칭이 먼저, 차수는 단계 순으로 묶고 차수가 없는 유형은 뺀다")
    void groupsByChapterThenTrackThenPhase() {
        // given
        List<Row> rows = List.of(
            row(2L, "티라노", MatchingType.PLAN_DESIGN, regular(21L, MatchingPhase.SECOND, NOW.plus(HOUR))),
            row(2L, "티라노", MatchingType.PLAN_DESIGN, regular(20L, MatchingPhase.FIRST, NOW.plus(HOUR))),
            row(2L, "티라노", MatchingType.PLAN_DEVELOPER, regular(22L, MatchingPhase.FIRST, NOW.plus(HOUR))),
            row(1L, "수달", MatchingType.PLAN_DESIGN, regular(10L, MatchingPhase.FIRST, NOW.plus(HOUR))));

        // when
        RoundBoard board = RoundBoard.of(rows, NOW, BUFFER);

        // then
        assertThat(board.observedAt()).isEqualTo(NOW);
        assertThat(board.chapters()).extracting(RoundBoard.Chapter::name).containsExactly("수달", "티라노");
        assertThat(board.chapters().getFirst().tracks()).extracting(RoundBoard.Track::type)
            .containsExactly(MatchingType.PLAN_DESIGN);
        assertThat(board.chapters().get(1).tracks()).extracting(RoundBoard.Track::type)
            .containsExactly(MatchingType.PLAN_DEVELOPER, MatchingType.PLAN_DESIGN);
        assertThat(board.chapters().get(1).tracks().get(1).rounds()).extracting(Round::roundId)
            .containsExactly(20L, 21L);
        assertThat(board.chapters().get(1).tracks().get(1).rounds()).extracting(Round::name)
            .containsExactly("FIRST", "SECOND");
    }

    @Test
    @DisplayName("막 등록한 묶음은 1차만 지원 시작으로 넘길 수 있고 2차는 앞 차수 발표 전이라 다음 단계가 없다")
    void onlyFirstRoundCanStartWhenFreshlyRegistered() {
        // given
        RoundTimes first = regular(1L, MatchingPhase.FIRST, NOW.plus(HOUR));
        RoundTimes second = regular(2L, MatchingPhase.SECOND, NOW.plus(Duration.ofDays(2)));

        // when
        List<Round> rounds = rounds(first, second);

        // then
        assertThat(rounds).extracting(Round::stage).containsExactly(RoundStage.BEFORE_START, RoundStage.BEFORE_START);
        assertThat(rounds).extracting(Round::nextStep).containsExactly(AdvanceStep.APPLICATION_START, null);
        assertThat(rounds).extracting(Round::blockedReason).containsExactly(null, BlockedReason.PREVIOUS_UNPUBLISHED);
        assertThat(rounds).extracting(Round::waitUntil).containsOnlyNulls();
    }

    @Test
    @DisplayName("선발 마감이 지났는데 자동 선발 전이면 다음 단계 없이 선발 마감 + 버퍼까지 기다린다")
    void awaitingAutoDecisionWaitsUntilDeadlinePlusBuffer() {
        // given
        Instant deadline = NOW.minusSeconds(10);
        RoundTimes first = new RoundTimes(1L, MatchingPhase.FIRST, deadline.minus(HOUR.multipliedBy(2)),
            deadline.minus(HOUR), deadline, NOW.plus(Duration.ofDays(1)), null, null);

        // when
        Round round = rounds(first).getFirst();

        // then
        assertThat(round.stage()).isEqualTo(RoundStage.AWAITING_AUTO_DECISION);
        assertThat(round.nextStep()).isNull();
        assertThat(round.blockedReason()).isEqualTo(BlockedReason.SERVER_WORKING);
        assertThat(round.waitUntil()).isEqualTo(deadline.plus(BUFFER));
    }

    @Test
    @DisplayName("자동 선발 뒤 발표 시각 전이면 발표로 넘길 수 있고, 발표 시각이 지났는데 공개 전이면 발표 시각 + 3초까지 기다린다")
    void publishWaitsOnlyAfterPublishTimeHasPassed() {
        // given
        Instant deadline = NOW.minus(HOUR);
        RoundTimes beforePublish = new RoundTimes(1L, MatchingPhase.FIRST, deadline.minus(HOUR.multipliedBy(2)),
            deadline.minus(HOUR), deadline, NOW.plus(HOUR), deadline.plus(BUFFER), null);
        Instant publishAt = NOW.minusSeconds(1);
        RoundTimes publishing = beforePublish.withSchedule(beforePublish.startsAt(), beforePublish.endsAt(),
            deadline, publishAt);

        // when
        Round waitingForButton = rounds(beforePublish).getFirst();
        Round waitingForServer = rounds(publishing).getFirst();

        // then
        assertThat(waitingForButton.stage()).isEqualTo(RoundStage.AWAITING_PUBLISH);
        assertThat(waitingForButton.nextStep()).isEqualTo(AdvanceStep.RESULT_PUBLISH);
        assertThat(waitingForButton.waitUntil()).isNull();
        assertThat(waitingForButton.blockedReason()).isNull();
        assertThat(waitingForServer.nextStep()).isNull();
        assertThat(waitingForServer.blockedReason()).isEqualTo(BlockedReason.SERVER_WORKING);
        assertThat(waitingForServer.waitUntil()).isEqualTo(publishAt.plusSeconds(3));
    }

    @Test
    @DisplayName("랜덤 매칭은 3차가 공개되면 공개 시각 + 버퍼까지 랜덤 배정을 기다리고, 3차 공개 전이면 기다릴 시각이 없다")
    void randomAssignmentWaitsFromThirdPublication() {
        // given
        Instant thirdPublishedAt = NOW.minusSeconds(20);
        RoundTimes thirdPublished = published(3L, MatchingPhase.THIRD, thirdPublishedAt);
        RoundTimes thirdPending = regular(3L, MatchingPhase.THIRD, NOW.plus(HOUR));
        RoundTimes random = new RoundTimes(4L, MatchingPhase.RANDOM_MATCHING, NOW.plus(Duration.ofDays(1)),
            NOW.plus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(3)), null, null);

        // when
        Round afterThird = rounds(thirdPublished, random).get(1);
        Round beforeThird = rounds(thirdPending, random).get(1);

        // then
        assertThat(afterThird.stage()).isEqualTo(RoundStage.AWAITING_ASSIGNMENT);
        assertThat(afterThird.nextStep()).isNull();
        assertThat(afterThird.waitUntil()).isEqualTo(thirdPublishedAt.plus(BUFFER));
        assertThat(afterThird.blockedReason()).isEqualTo(BlockedReason.SERVER_WORKING);
        assertThat(beforeThird.waitUntil()).isNull();
        assertThat(beforeThird.blockedReason()).isEqualTo(BlockedReason.PREVIOUS_UNPUBLISHED);
    }

    @Test
    @DisplayName("랜덤 배정이 끝나면 조정 시작으로 넘길 수 있다")
    void assignedRandomRoundCanStartAdjustment() {
        // given
        RoundTimes third = published(3L, MatchingPhase.THIRD, NOW.minus(HOUR));
        RoundTimes random = new RoundTimes(4L, MatchingPhase.RANDOM_MATCHING, NOW.plus(Duration.ofDays(1)),
            NOW.plus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(2)), NOW.plus(Duration.ofDays(3)),
            NOW.minus(Duration.ofMinutes(30)), null);

        // when
        Round round = rounds(third, random).get(1);

        // then
        assertThat(round.stage()).isEqualTo(RoundStage.ASSIGNED);
        assertThat(round.nextStep()).isEqualTo(AdvanceStep.ADJUSTMENT_START);
        assertThat(round.blockedReason()).isNull();
        assertThat(round.waitUntil()).isNull();
    }

    @Test
    @DisplayName("발표된 차수는 다음 단계도 기다릴 시각도 없다")
    void publishedRoundHasNothingLeft() {
        // when
        Round round = rounds(published(1L, MatchingPhase.FIRST, NOW.minus(HOUR))).getFirst();

        // then
        assertThat(round.stage()).isEqualTo(RoundStage.PUBLISHED);
        assertThat(round.nextStep()).isNull();
        assertThat(round.blockedReason()).isEqualTo(BlockedReason.FINISHED);
        assertThat(round.waitUntil()).isNull();
    }

    @Test
    @DisplayName("발표 시각이 없는 차수가 묶음에 있으면 넘길 수 없고 그 까닭을 발표 시각 없음으로 알려 준다")
    void missingPublishTimeBlocksAdvance() {
        // given
        RoundTimes legacy = new RoundTimes(1L, MatchingPhase.FIRST, NOW.plus(HOUR), NOW.plus(Duration.ofDays(1)),
            NOW.plus(Duration.ofDays(1)).plus(HOUR), null, null, null);

        // when
        Round round = rounds(legacy).getFirst();

        // then
        assertThat(round.nextStep()).isNull();
        assertThat(round.blockedReason()).isEqualTo(BlockedReason.MISSING_PUBLISH_TIME);
        assertThat(round.waitUntil()).isNull();
    }

    private static List<Round> rounds(RoundTimes... times) {
        List<Row> rows = Arrays.stream(times)
            .map(each -> row(1L, "수달", MatchingType.PLAN_DEVELOPER, each)).toList();
        return RoundBoard.of(rows, NOW, BUFFER).chapters().getFirst().tracks().getFirst().rounds();
    }

    private static Row row(Long chapterId, String chapterName, MatchingType type, RoundTimes times) {
        return new Row(chapterId, chapterName, type, times.phase().name(), times);
    }

    private static RoundTimes regular(Long roundId, MatchingPhase phase, Instant startsAt) {
        Instant endsAt = startsAt.plus(Duration.ofDays(1));
        Instant deadline = endsAt.plus(HOUR);
        return new RoundTimes(roundId, phase, startsAt, endsAt, deadline, deadline.plus(HOUR), null, null);
    }

    private static RoundTimes published(Long roundId, MatchingPhase phase, Instant publishedAt) {
        Instant publishAt = publishedAt.minusSeconds(3);
        Instant deadline = publishAt.minus(HOUR);
        return new RoundTimes(roundId, phase, deadline.minus(Duration.ofDays(2)), deadline.minus(Duration.ofDays(1)),
            deadline, publishAt, deadline.plus(BUFFER), publishedAt);
    }
}
