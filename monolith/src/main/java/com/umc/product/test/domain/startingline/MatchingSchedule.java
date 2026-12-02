package com.umc.product.test.domain.startingline;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;

/**
 * 출발선이 쓰는 매칭 4차수 일정. 기준일 자정(KST)에서 1차는 0일, 2차는 2일, 3차는 4일, 랜덤은 6일에 시작한다. 1~3차는
 * 다음 날 12시에 지원을 닫고 20시에 선발을 마감하고 22시에 발표한다. 랜덤은 시작한 날 20시에 마감하고 22시에 발표한다.
 */
public final class MatchingSchedule {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DEVELOPER_START_AFTER_DAYS = 7;
    private static final int DESIGN_START_BEFORE_DAYS = 21;
    private static final LocalTime APPLICATION_CLOSE = LocalTime.of(12, 0);
    private static final LocalTime DECISION_DEADLINE = LocalTime.of(20, 0);
    private static final LocalTime RESULT_PUBLISH = LocalTime.of(22, 0);

    private MatchingSchedule() {
    }

    /** 운영처럼 이미 끝난 기획-디자인 매칭. 시딩한 날 기준 3주 전에 시작한다. */
    public static List<ScheduledRound> finishedDesign(Instant now) {
        return rounds(MatchingType.PLAN_DESIGN, today(now).minusDays(DESIGN_START_BEFORE_DAYS));
    }

    /** 곧 시작할 기획-개발자 매칭. 시딩한 날 기준 1주 뒤에 시작한다. */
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
            String phaseName = switch (phase) {
                case FIRST -> "1차";
                case SECOND -> "2차";
                case THIRD -> "3차";
                case RANDOM_MATCHING -> "랜덤";
            };
            return type.getDisplayName().replace(" 매칭", " " + phaseName + " 매칭");
        }
    }
}
