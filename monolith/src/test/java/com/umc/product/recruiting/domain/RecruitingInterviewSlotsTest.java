package com.umc.product.recruiting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.umc.product.common.domain.enums.ChallengerTrack;

@DisplayName("면접 가능 시간 칸")
class RecruitingInterviewSlotsTest {

    private static final Instant DOCUMENT_START = Instant.parse("2026-10-01T00:00:00Z");
    private static final Instant DOCUMENT_END = Instant.parse("2026-10-08T00:00:00Z");
    private static final Instant DOCUMENT_RESULT = Instant.parse("2026-10-09T00:00:00Z");
    private static final Instant FINAL_RESULT = Instant.parse("2026-10-31T00:00:00Z");

    @Test
    @DisplayName("면접 기간의 날짜마다 09:00~20:00을 30분 칸으로 나누고, 종료 시각이 자정이면 그 날은 넣지 않는다")
    void createsHalfHourSlotsPerInterviewDate() {
        // when
        RecruitingInterviewSlots slots = RecruitingInterviewSlots.of(interviewRound(
            Instant.parse("2026-10-10T00:00:00+09:00"),
            Instant.parse("2026-10-16T00:00:00+09:00")
        ));

        // then
        assertThat(slots.startTimes()).hasSize(6 * 22);
    }

    @Test
    @DisplayName("첫날은 면접 시작 시각부터 칸을 만든다")
    void trimsFirstDayToInterviewStart() {
        // when
        RecruitingInterviewSlots slots = RecruitingInterviewSlots.of(interviewRound(
            Instant.parse("2026-10-10T13:00:00+09:00"),
            Instant.parse("2026-10-11T20:00:00+09:00")
        ));

        // then
        assertThat(slots.startTimes()).hasSize(14 + 22);
        assertThat(slots.startTimes().getFirst()).isEqualTo(Instant.parse("2026-10-10T13:00:00+09:00"));
    }

    @Test
    @DisplayName("마지막 날은 칸 끝이 면접 종료 시각을 넘지 않는 칸까지만 만든다")
    void trimsLastDayToInterviewEnd() {
        // when
        RecruitingInterviewSlots slots = RecruitingInterviewSlots.of(interviewRound(
            Instant.parse("2026-10-10T09:00:00+09:00"),
            Instant.parse("2026-10-11T12:00:00+09:00")
        ));

        // then
        assertThat(slots.startTimes()).hasSize(22 + 6);
        assertThat(slots.startTimes().getLast()).isEqualTo(Instant.parse("2026-10-11T11:30:00+09:00"));
    }

    @Test
    @DisplayName("면접 기간 날짜의 09:00·19:30 칸 시작 시각은 고를 수 있다")
    void acceptsSlotStartTimes() {
        // given
        RecruitingInterviewSlots slots = twoDaySlots();

        // when
        boolean contained = slots.containsAll(List.of(
            Instant.parse("2026-10-10T09:00:00+09:00"),
            Instant.parse("2026-10-11T19:30:00+09:00")
        ));

        // then
        assertThat(contained).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "2026-10-12T10:00:00+09:00",
        "2026-10-10T08:30:00+09:00",
        "2026-10-10T20:00:00+09:00",
        "2026-10-10T09:15:00+09:00"
    })
    @DisplayName("면접 기간 밖 날짜, 09:00 전, 20:00 이후, 30분 칸이 아닌 시각은 고를 수 없다")
    void rejectsTimesOutsideSlots(String time) {
        // given
        RecruitingInterviewSlots slots = twoDaySlots();

        // when
        boolean contained = slots.containsAll(List.of(Instant.parse(time)));

        // then
        assertThat(contained).isFalse();
    }

    @Test
    @DisplayName("면접이 없는 회차는 칸이 없어 어떤 시각도 고를 수 없다")
    void roundWithoutInterviewHasNoSlots() {
        // given
        RecruitingRound round = round(false, null, null);

        // when
        RecruitingInterviewSlots slots = RecruitingInterviewSlots.of(round);

        // then
        assertThat(slots.startTimes()).isEmpty();
        assertThat(slots.containsAll(List.of(Instant.parse("2026-10-10T09:00:00+09:00")))).isFalse();
    }

    private static RecruitingInterviewSlots twoDaySlots() {
        return RecruitingInterviewSlots.of(interviewRound(
            Instant.parse("2026-10-10T09:00:00+09:00"),
            Instant.parse("2026-10-11T20:00:00+09:00")
        ));
    }

    private static RecruitingRound interviewRound(Instant interviewStartAt, Instant interviewEndAt) {
        return round(true, interviewStartAt, interviewEndAt);
    }

    private static RecruitingRound round(boolean interviewRequired, Instant interviewStartAt, Instant interviewEndAt) {
        return RecruitingRound.createRegular(
            RecruitingSeason.create(1L, 10L),
            RecruitingRoundConfiguration.of(
                List.of(ChallengerTrack.PLAN),
                false,
                DOCUMENT_START,
                DOCUMENT_END,
                DOCUMENT_RESULT,
                interviewRequired,
                interviewStartAt,
                interviewEndAt,
                FINAL_RESULT,
                null,
                "공고 본문",
                null
            )
        );
    }
}
