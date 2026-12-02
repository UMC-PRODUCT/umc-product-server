package com.umc.product.test.domain.startingline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.domain.startingline.MatchingSchedule.ScheduledRound;

@DisplayName("출발선 매칭 일정")
class MatchingScheduleTest {

    private static final Instant NOW = ZonedDateTime.of(2026, 12, 2, 23, 30, 0, 0, MatchingSchedule.KST).toInstant();

    @Test
    @DisplayName("개발자 차수는 시딩한 날 KST 자정 7일 뒤에 1차를 열고 2·4·6일 뒤에 다음 차수를 연다")
    void developerRoundsStartAWeekLater() {
        List<ScheduledRound> rounds = MatchingSchedule.upcomingDeveloper(NOW);

        assertThat(rounds).extracting(ScheduledRound::type).containsOnly(MatchingType.PLAN_DEVELOPER);
        assertThat(rounds).extracting(ScheduledRound::phase).containsExactly(MatchingPhase.values());
        assertThat(rounds.getFirst()).isEqualTo(new ScheduledRound(MatchingType.PLAN_DEVELOPER, MatchingPhase.FIRST,
            kst(12, 9, 0), kst(12, 10, 12), kst(12, 10, 20), kst(12, 10, 22)));
        assertThat(rounds.get(1).startsAt()).isEqualTo(kst(12, 11, 0));
        assertThat(rounds.get(2).startsAt()).isEqualTo(kst(12, 13, 0));
        assertThat(rounds.get(3)).isEqualTo(new ScheduledRound(MatchingType.PLAN_DEVELOPER,
            MatchingPhase.RANDOM_MATCHING, kst(12, 15, 0), kst(12, 15, 20), kst(12, 15, 20), kst(12, 15, 22)));
        assertThat(rounds.getFirst().name()).isEqualTo("기획-개발자 1차 매칭");
        assertThat(rounds.get(3).name()).isEqualTo("기획-개발자 랜덤 매칭");
    }

    @Test
    @DisplayName("디자인 차수는 같은 모양으로 3주 전에 열려 시딩 시각 전에 발표까지 끝나 있다")
    void designRoundsAreOverBeforeSeeding() {
        List<ScheduledRound> rounds = MatchingSchedule.finishedDesign(NOW);

        assertThat(rounds).extracting(ScheduledRound::type).containsOnly(MatchingType.PLAN_DESIGN);
        assertThat(rounds.getFirst().startsAt()).isEqualTo(kst(11, 11, 0));
        assertThat(rounds).allSatisfy(round -> assertThat(round.resultPublishAt()).isBefore(NOW));
    }

    @Test
    @DisplayName("두 일정 모두 운영 차수 규칙(시작 < 종료 < 마감, 발표는 마감 5분 뒤 이후, 랜덤은 종료 = 마감, 차수 순서)을 지킨다")
    void schedulesSatisfyRoundInvariants() {
        for (List<ScheduledRound> rounds : List.of(
            MatchingSchedule.finishedDesign(NOW), MatchingSchedule.upcomingDeveloper(NOW))) {
            for (int index = 0; index < rounds.size(); index++) {
                ScheduledRound round = rounds.get(index);
                assertThatCode(() -> ProjectMatchingRound.validateSchedule(round.type(), round.phase(),
                    round.startsAt(), round.endsAt(), round.decisionDeadline(), round.resultPublishAt()))
                    .doesNotThrowAnyException();
                if (index > 0) {
                    ScheduledRound previous = rounds.get(index - 1);
                    assertThatCode(() -> ProjectMatchingRound.validatePhaseSequence(previous.decisionDeadline(),
                        previous.resultPublishAt(), round.startsAt(), Duration.ofMinutes(1)))
                        .doesNotThrowAnyException();
                }
            }
        }
    }

    private static Instant kst(int month, int day, int hour) {
        return ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, MatchingSchedule.KST).toInstant();
    }
}
