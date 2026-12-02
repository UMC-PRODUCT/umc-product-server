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

public record RoundBoard(Instant observedAt, List<Chapter> chapters) {

    static final List<MatchingType> TRACK_ORDER = List.of(MatchingType.PLAN_DEVELOPER, MatchingType.PLAN_DESIGN);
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
        BlockedReason blockedReason,
        Instant waitUntil
    ) {
    }

    /** {@code nextStep}이 없는 까닭. {@code nextStep}이 있으면 {@code null}이다. */
    public enum BlockedReason {
        SERVER_WORKING,
        PREVIOUS_UNPUBLISHED,
        MISSING_PUBLISH_TIME,
        FINISHED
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
            .map(times -> round(sequence, times, rows.get(times.roundId()).roundName(), now, deadlineBuffer))
            .toList();
        return Optional.of(new Track(type, rounds));
    }

    private static Round round(MatchingSequence sequence, RoundTimes times, String name, Instant now,
                               Duration deadlineBuffer) {
        AdvanceStep nextStep = nextStep(sequence, times, now);
        Instant waitUntil = waitUntil(sequence, times, now, deadlineBuffer);
        return new Round(times.roundId(), name, sequence.type(), times.phase(), times.startsAt(), times.endsAt(),
            times.decisionDeadline(), times.resultPublishAt(), times.stageAt(now), times.autoDecided(),
            times.published(), nextStep, nextStep == null ? blockedReason(sequence, times, waitUntil) : null,
            waitUntil);
    }

    private static AdvanceStep nextStep(MatchingSequence sequence, RoundTimes round, Instant now) {
        return AdvanceStep.of(round.phase()).stream()
            .filter(step -> step.timeOf(round) == null || step.timeOf(round).isAfter(now))
            .findFirst()
            .filter(step -> AdvancePlanner.plan(sequence, round.roundId(), step, now) instanceof Rewrite)
            .orElse(null);
    }

    private static BlockedReason blockedReason(MatchingSequence sequence, RoundTimes round, Instant waitUntil) {
        if (round.published()) {
            return BlockedReason.FINISHED;
        }
        if (waitUntil != null) {
            return BlockedReason.SERVER_WORKING;
        }
        if (sequence.rounds().stream().anyMatch(each -> each.resultPublishAt() == null)) {
            return BlockedReason.MISSING_PUBLISH_TIME;
        }
        boolean previousUnpublished = sequence.previous(round.roundId()).filter(previous -> !previous.published())
            .isPresent();
        return previousUnpublished ? BlockedReason.PREVIOUS_UNPUBLISHED : BlockedReason.SERVER_WORKING;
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

    private static Optional<Instant> thirdPublishedAt(MatchingSequence sequence) {
        return sequence.rounds().stream()
            .filter(round -> round.phase() == MatchingPhase.THIRD && round.autoDecided())
            .findFirst()
            .flatMap(RoundBoard::publishedAt);
    }

    private static Optional<Instant> publishedAt(RoundTimes third) {
        if (third.published()) {
            return Optional.of(third.resultPublishedAt());
        }
        if (third.resultPublishAt() == null) {
            return Optional.of(third.autoDecisionExecutedAt());
        }
        return Optional.empty();
    }
}
