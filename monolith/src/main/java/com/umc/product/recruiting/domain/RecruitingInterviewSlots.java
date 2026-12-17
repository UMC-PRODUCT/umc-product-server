package com.umc.product.recruiting.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 지원서에서 고를 수 있는 면접 가능 시간 칸. 회차 면접 기간의 날짜마다(한국 시간) 09:00~20:00을 30분 칸으로 나눈 시작 시각 중
 * 면접 기간 안에 완전히 들어가는 칸만 쓴다. 면접이 없는 회차는 칸이 없다.
 */
public final class RecruitingInterviewSlots {

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalTime FIRST_SLOT_START = LocalTime.of(9, 0);
    private static final LocalTime LAST_SLOT_END = LocalTime.of(20, 0);
    private static final Duration SLOT_LENGTH = Duration.ofMinutes(30);

    private final List<Instant> startTimes;
    private final Set<Instant> startTimeSet;

    private RecruitingInterviewSlots(List<Instant> startTimes) {
        this.startTimes = List.copyOf(startTimes);
        this.startTimeSet = Set.copyOf(startTimes);
    }

    /**
     * 면접 기간은 시작 시각의 날짜부터 종료 시각 직전의 날짜까지다(종료 시각이 자정이면 그 날은 넣지 않는다).
     * 첫날은 시작 시각부터, 마지막 날은 종료 시각까지만 칸을 만든다(칸 시작 ≥ 시작 시각, 칸 끝 ≤ 종료 시각).
     */
    public static RecruitingInterviewSlots of(RecruitingRound round) {
        if (!round.isInterviewRequired() || round.getInterviewStartAt() == null || round.getInterviewEndAt() == null) {
            return new RecruitingInterviewSlots(List.of());
        }
        Instant interviewStartAt = round.getInterviewStartAt();
        Instant interviewEndAt = round.getInterviewEndAt();
        LocalDate firstDate = LocalDate.ofInstant(interviewStartAt, KOREA_ZONE);
        LocalDate lastDate = LocalDate.ofInstant(interviewEndAt.minusNanos(1), KOREA_ZONE);
        List<Instant> startTimes = new ArrayList<>();
        for (LocalDate date = firstDate; !date.isAfter(lastDate); date = date.plusDays(1)) {
            for (LocalTime time = FIRST_SLOT_START;
                !time.plus(SLOT_LENGTH).isAfter(LAST_SLOT_END);
                time = time.plus(SLOT_LENGTH)) {
                Instant slotStart = date.atTime(time).atZone(KOREA_ZONE).toInstant();
                if (!slotStart.isBefore(interviewStartAt) && !slotStart.plus(SLOT_LENGTH).isAfter(interviewEndAt)) {
                    startTimes.add(slotStart);
                }
            }
        }
        return new RecruitingInterviewSlots(startTimes);
    }

    public List<Instant> startTimes() {
        return startTimes;
    }

    public boolean containsAll(Collection<Instant> times) {
        return startTimeSet.containsAll(times);
    }
}
