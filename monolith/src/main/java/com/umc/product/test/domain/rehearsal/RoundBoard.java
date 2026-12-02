package com.umc.product.test.domain.rehearsal;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.test.domain.rehearsal.AdvanceDecision.Rewrite;

/**
 * 기수 하나의 매칭 차수를 지부·유형별로 묶은 진행판. 지부는 ID 순, 유형은 개발 매칭이 먼저, 차수는 단계 순이다.
 */
public record RoundBoard(Instant observedAt, List<Chapter> chapters) {

    static final List<MatchingType> TRACK_ORDER = List.of(MatchingType.PLAN_DEVELOPER, MatchingType.PLAN_DESIGN);
    /** 운영 스케줄러가 발표 시각 뒤 결과 공개를 실행하기까지 두는 간격. */
    static final Duration PUBLICATION_BUFFER = Duration.ofSeconds(3);

    public RoundBoard {
        chapters = List.copyOf(chapters);
    }

    public record Row(Long chapterId, String chapterName, MatchingType type, String roundName, RoundTimes times) {
    }

    public record Chapter(Long chapterId, String name, List<Track> tracks) {
        public Chapter {
            tracks = List.copyOf(tracks);
        }
    }

    public record Track(MatchingType type, List<Round> rounds) {
        public Track {
            rounds = List.copyOf(rounds);
        }
    }

    /**
     * @param nextStep  지금 차수 넘기기 API가 받는 단계. 기다리는 중이거나 앞 차수가 남았거나 끝났으면 null
     * @param waitUntil 서버가 자동 선발·랜덤 배정·결과 공개를 실행할 예정 시각. 서버가 할 일이 없으면 null
     */
    public record Round(
        Long roundId,
        String name,
        MatchingType type,
        MatchingPhase phase,
        Instant startsAt,
        Instant endsAt,
        Instant decisionDeadline,
        Instant resultPublishAt,
        RoundStage stage,
        boolean autoDecided,
        boolean published,
        AdvanceStep nextStep,
        Instant waitUntil
    ) {
    }

    public static RoundBoard of(List<Row> rows, Instant now, Duration deadlineBuffer) {
        Map<Long, List<Row>> byChapter = rows.stream()
            .collect(Collectors.groupingBy(Row::chapterId, TreeMap::new, Collectors.toList()));
        List<Chapter> chapters = byChapter.values().stream()
            .map(chapterRows -> new Chapter(chapterRows.getFirst().chapterId(), chapterRows.getFirst().chapterName(),
                TRACK_ORDER.stream()
                    .map(type -> track(type, chapterRows, now, deadlineBuffer))
                    .flatMap(Optional::stream)
                    .toList()))
            .toList();
        return new RoundBoard(now, chapters);
    }

    private static Optional<Track> track(MatchingType type, List<Row> chapterRows, Instant now,
                                         Duration deadlineBuffer) {
        Map<Long, Row> rows = chapterRows.stream().filter(row -> row.type() == type)
            .collect(Collectors.toMap(row -> row.times().roundId(), Function.identity()));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        MatchingSequence sequence = new MatchingSequence(type, chapterRows.getFirst().chapterId(),
            rows.values().stream().map(Row::times).toList());
        List<Round> rounds = sequence.rounds().stream()
            .map(times -> new Round(times.roundId(), rows.get(times.roundId()).roundName(), type, times.phase(),
                times.startsAt(), times.endsAt(), times.decisionDeadline(), times.resultPublishAt(),
                times.stageAt(now), times.autoDecided(), times.published(),
                nextStep(sequence, times, now), waitUntil(sequence, times, now, deadlineBuffer)))
            .toList();
        return Optional.of(new Track(type, rounds));
    }

    private static AdvanceStep nextStep(MatchingSequence sequence, RoundTimes round, Instant now) {
        return AdvanceStep.of(round.phase()).stream()
            .filter(step -> step.timeOf(round) == null || step.timeOf(round).isAfter(now))
            .findFirst()
            .filter(step -> AdvancePlanner.plan(sequence, round.roundId(), step, now) instanceof Rewrite)
            .orElse(null);
    }

    private static Instant waitUntil(MatchingSequence sequence, RoundTimes round, Instant now,
                                     Duration deadlineBuffer) {
        if (round.published()) {
            return null;
        }
        if (round.autoDecided()) {
            Instant publishAt = round.resultPublishAt();
            return publishAt != null && !now.isBefore(publishAt) ? publishAt.plus(PUBLICATION_BUFFER) : null;
        }
        if (round.phase() == MatchingPhase.RANDOM_MATCHING) {
            return thirdPublishedAt(sequence).map(at -> at.plus(deadlineBuffer)).orElse(null);
        }
        return now.isAfter(round.decisionDeadline()) ? round.decisionDeadline().plus(deadlineBuffer) : null;
    }

    /** 운영 스케줄러와 같이, 발표 시각이 없는 기존 3차는 자동 선발과 동시에 공개된 것으로 본다. */
    private static Optional<Instant> thirdPublishedAt(MatchingSequence sequence) {
        return sequence.rounds().stream()
            .filter(round -> round.phase() == MatchingPhase.THIRD && round.autoDecided())
            .findFirst()
            .map(third -> third.published() ? third.resultPublishedAt()
                : third.resultPublishAt() == null ? third.autoDecisionExecutedAt() : null);
    }
}
