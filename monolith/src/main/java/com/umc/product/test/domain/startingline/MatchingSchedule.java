package com.umc.product.test.domain.startingline;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.domain.rehearsal.RoundTimes;

public final class MatchingSchedule {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEVELOPER_START_AFTER_DAYS = 7;
    private static final int DESIGN_START_BEFORE_DAYS = 21;
    private static final LocalTime APPLICATION_CLOSE = LocalTime.of(12, 0);
    private static final LocalTime DECISION_DEADLINE = LocalTime.of(20, 0);
    private static final LocalTime RESULT_PUBLISH = LocalTime.of(22, 0);

    private MatchingSchedule() {
    }

    /** 운영 스케줄러가 자동 선발(선발 마감 + 버퍼)과 발표(발표 시각)를 마친 기록과 같게 둔다. */
    public static List<FinishedRound> finishedDesign(Instant now, Duration deadlineBuffer) {
        return rounds(MatchingType.PLAN_DESIGN, today(now).minusDays(DESIGN_START_BEFORE_DAYS)).stream()
            .map(round -> new FinishedRound(round, round.decisionDeadline().plus(deadlineBuffer),
                round.resultPublishAt()))
            .toList();
    }

    public static DesignerSelection designerSelection(RoundTimes round) {
        return new DesignerSelection(round.roundId(), round.decisionDeadline(), round.resultPublishedAt());
    }

    public static List<ScheduledRound> upcomingDeveloper(Instant now) {
        return rounds(MatchingType.PLAN_DEVELOPER, today(now).plusDays(DEVELOPER_START_AFTER_DAYS));
    }

    private static LocalDate today(Instant now) {
        return now.atZone(KST).toLocalDate();
    }

    private static List<ScheduledRound> rounds(MatchingType type, LocalDate base) {
        return List.of(MatchingPhase.values()).stream().map(phase -> round(type, phase, base)).toList();
    }

    private static ScheduledRound round(MatchingType type, MatchingPhase phase, LocalDate base) {
        LocalDate start = base.plusDays(2L * phase.ordinal());
        LocalDate close = phase == MatchingPhase.RANDOM_MATCHING ? start : start.plusDays(1);
        Instant decisionDeadline = at(close, DECISION_DEADLINE);
        Instant endsAt = phase == MatchingPhase.RANDOM_MATCHING ? decisionDeadline : at(close, APPLICATION_CLOSE);
        return new ScheduledRound(type, phase, at(start, LocalTime.MIDNIGHT), endsAt, decisionDeadline,
            at(close, RESULT_PUBLISH));
    }

    private static Instant at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(KST).toInstant();
    }

    public record ScheduledRound(
        MatchingType type,
        MatchingPhase phase,
        Instant startsAt,
        Instant endsAt,
        Instant decisionDeadline,
        Instant resultPublishAt
    ) {
        public String name() {
            String track = switch (type) {
                case PLAN_DESIGN -> "기획-디자인";
                case PLAN_DEVELOPER -> "기획-개발자";
            };
            String phaseName = switch (phase) {
                case FIRST -> "1차";
                case SECOND -> "2차";
                case THIRD -> "3차";
                case RANDOM_MATCHING -> "랜덤";
            };
            return track + " " + phaseName + " 매칭";
        }
    }

    public record FinishedRound(ScheduledRound round, Instant autoDecisionExecutedAt, Instant resultPublishedAt) {
    }

    public record DesignerSelection(Long roundId, Instant decidedAt, Instant statusUpdatedAt) {
    }
}
