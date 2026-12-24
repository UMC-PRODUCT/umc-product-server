package com.umc.product.test.application.service.rehearsal;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.project.application.port.in.command.CreateDraftProjectUseCase;
import com.umc.product.project.application.port.in.command.PublishProjectUseCase;
import com.umc.product.project.application.port.in.command.SubmitProjectUseCase;
import com.umc.product.project.application.port.in.command.UpdatePartQuotasUseCase;
import com.umc.product.project.application.port.in.command.UpdateProjectMatchingRoundUseCase;
import com.umc.product.project.application.port.in.command.UpdateProjectUseCase;
import com.umc.product.project.application.port.in.command.UpsertProjectApplicationFormUseCase;
import com.umc.product.project.application.port.in.command.dto.CreateDraftProjectCommand;
import com.umc.product.project.application.port.in.command.dto.CreateProjectMatchingRoundCommand;
import com.umc.product.project.application.port.in.command.dto.PublishProjectCommand;
import com.umc.product.project.application.port.in.command.dto.SubmitProjectCommand;
import com.umc.product.project.application.port.in.command.dto.UpdatePartQuotasCommand;
import com.umc.product.project.application.port.in.command.dto.UpdateProjectCommand;
import com.umc.product.project.application.port.in.command.dto.UpsertApplicationFormCommand;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.project.domain.enums.ProjectStatus;
import com.umc.product.test.application.port.in.command.SeedStartingLineUseCase;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ChapterLine;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.DesignerLine;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.ProjectOutcome;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.Role;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.RoundLine;
import com.umc.product.test.application.port.in.command.dto.StartingLineResult.StepFailure;
import com.umc.product.test.application.port.out.FinishedDesignMatchingWritePort;
import com.umc.product.test.application.port.out.ListMatchingRoundsPort;
import com.umc.product.test.application.port.out.SeedProjectReadPort;
import com.umc.product.test.application.service.DummyApplicationFormFactory;
import com.umc.product.test.application.service.SeedFailureCode;
import com.umc.product.test.domain.exception.SeedErrorCode;
import com.umc.product.test.domain.exception.SeedRehearsalException;
import com.umc.product.test.domain.rehearsal.RoundBoard;
import com.umc.product.test.domain.rehearsal.RoundTimes;
import com.umc.product.test.domain.roster.RehearsalCast;
import com.umc.product.test.domain.roster.RosterKey;
import com.umc.product.test.domain.startingline.ChapterStep;
import com.umc.product.test.domain.startingline.ChapterStep.ChapterState;
import com.umc.product.test.domain.startingline.DesignerPlacement;
import com.umc.product.test.domain.startingline.MatchingSchedule;
import com.umc.product.test.domain.startingline.OwnedProject;
import com.umc.product.test.domain.startingline.ProjectQuota;
import com.umc.product.test.domain.startingline.QuotaApportionment;
import com.umc.product.test.domain.startingline.StartingLinePlan;
import com.umc.product.test.domain.startingline.StartingLineStep;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class StartingLineSeedService implements SeedStartingLineUseCase {

    private static final int MAX_PROJECT_STEPS = StartingLineStep.values().length;
    private static final String PLAN_LINK = "https://example.com/umc-rehearsal/plan/%s-%02d";

    private final RehearsalContextLoader contextLoader;
    private final GetMemberUseCase getMemberUseCase;
    private final SeedProjectReadPort seedProjectReadPort;
    private final ListMatchingRoundsPort listMatchingRoundsPort;
    private final FinishedDesignMatchingWritePort finishedDesignWritePort;
    private final CreateDraftProjectUseCase createDraftProjectUseCase;
    private final UpdateProjectUseCase updateProjectUseCase;
    private final UpsertProjectApplicationFormUseCase upsertProjectApplicationFormUseCase;
    private final SubmitProjectUseCase submitProjectUseCase;
    private final UpdatePartQuotasUseCase updatePartQuotasUseCase;
    private final PublishProjectUseCase publishProjectUseCase;
    private final UpdateProjectMatchingRoundUseCase updateProjectMatchingRoundUseCase;
    private final DummyApplicationFormFactory dummyApplicationFormFactory;
    private final Clock clock;
    private final Duration deadlineBuffer;

    public StartingLineSeedService(
        RehearsalContextLoader contextLoader,
        GetMemberUseCase getMemberUseCase,
        SeedProjectReadPort seedProjectReadPort,
        ListMatchingRoundsPort listMatchingRoundsPort,
        FinishedDesignMatchingWritePort finishedDesignWritePort,
        CreateDraftProjectUseCase createDraftProjectUseCase,
        UpdateProjectUseCase updateProjectUseCase,
        UpsertProjectApplicationFormUseCase upsertProjectApplicationFormUseCase,
        SubmitProjectUseCase submitProjectUseCase,
        UpdatePartQuotasUseCase updatePartQuotasUseCase,
        PublishProjectUseCase publishProjectUseCase,
        UpdateProjectMatchingRoundUseCase updateProjectMatchingRoundUseCase,
        DummyApplicationFormFactory dummyApplicationFormFactory,
        Clock clock,
        @Value("${app.project.matching-round.deadline-buffer-minutes:1}") long deadlineBufferMinutes
    ) {
        this.contextLoader = contextLoader;
        this.getMemberUseCase = getMemberUseCase;
        this.seedProjectReadPort = seedProjectReadPort;
        this.listMatchingRoundsPort = listMatchingRoundsPort;
        this.finishedDesignWritePort = finishedDesignWritePort;
        this.createDraftProjectUseCase = createDraftProjectUseCase;
        this.updateProjectUseCase = updateProjectUseCase;
        this.upsertProjectApplicationFormUseCase = upsertProjectApplicationFormUseCase;
        this.submitProjectUseCase = submitProjectUseCase;
        this.updatePartQuotasUseCase = updatePartQuotasUseCase;
        this.publishProjectUseCase = publishProjectUseCase;
        this.updateProjectMatchingRoundUseCase = updateProjectMatchingRoundUseCase;
        this.dummyApplicationFormFactory = dummyApplicationFormFactory;
        this.clock = clock;
        this.deadlineBuffer = Duration.ofMinutes(deadlineBufferMinutes);
    }

    @Override
    public StartingLineResult seed() {
        RehearsalContext context = contextLoader.load();
        RehearsalCast cast = context.cast();
        List<StartingLinePlan> plans = cast.chapters().stream().map(cast::startingLine).toList();
        Map<String, Long> memberIds = lookupAccounts(context, plans);
        Map<Long, OwnedProject> owned = seedProjectReadPort.listOwnedProjects(context.gisuId(), memberIds.values())
            .stream().collect(Collectors.toMap(OwnedProject::ownerMemberId, Function.identity()));
        Run run = new Run(context, memberIds, memberIds.get(context.superadminEmail()), owned);

        List<ChapterLine> chapters = new ArrayList<>();
        List<ProjectOutcome> projects = new ArrayList<>();
        for (StartingLinePlan plan : plans) {
            Long chapterId = context.chapterIds().get(plan.chapter());
            Map<ChallengerPart, Integer> headcount = QuotaApportionment.withinPopulation(
                cast.matchingHeadcount(plan.chapter()), seedProjectReadPort.remainingPopulation(context.gisuId(),
                    chapterId, plan.owners().stream().map(run::memberId).toList()));
            ChapterRun chapter = new ChapterRun(plan, chapterId,
                QuotaApportionment.apportion(headcount, plan.owners()));
            plan.owners().forEach(owner -> chapter.outcomes().put(owner, drive(run, chapter.job(owner))));
            chapters.add(advance(run, chapter));
            projects.addAll(chapter.outcomes().values());
        }
        return new StartingLineResult(chapters, projects);
    }

    private Map<String, Long> lookupAccounts(RehearsalContext context, List<StartingLinePlan> plans) {
        Set<String> emails = new HashSet<>();
        emails.add(context.superadminEmail());
        plans.forEach(plan -> {
            plan.owners().forEach(owner -> emails.add(owner.email()));
            plan.designers().forEach(designer -> emails.add(designer.email()));
        });
        Map<String, Long> memberIds = getMemberUseCase.findIdsByEmails(emails);
        if (memberIds.size() != emails.size()) {
            throw new SeedRehearsalException(SeedErrorCode.ACCOUNT_NOT_SEEDED,
                "출발선에 필요한 계정 " + emails.size() + "개 중 " + (emails.size() - memberIds.size()) + "개가 없습니다.");
        }
        return memberIds;
    }

    private ChapterLine advance(Run run, ChapterRun chapter) {
        ChapterFacts facts = readFacts(run, chapter);
        Optional<ChapterStep> next = ChapterStep.next(facts.state());
        List<ProjectOutcome> unpublished = chapter.outcomes().values().stream()
            .filter(outcome -> outcome.status() != ProjectStatus.IN_PROGRESS).toList();
        if (next.isPresent() && !unpublished.isEmpty()) {
            return chapterLine(run, chapter, facts, List.of(), blockedByProjects(next.get(), unpublished));
        }
        List<ChapterStep> applied = new ArrayList<>();
        StepFailure<ChapterStep> failure = null;
        while (next.isPresent() && failure == null) {
            ChapterStep step = next.get();
            failure = applied.contains(step)
                ? new StepFailure<>(step, null, step + "을 실행했지만 지부가 다음 단계로 넘어가지 않았습니다.")
                : execute(step, run, chapter, facts);
            if (failure == null) {
                applied.add(step);
                facts = readFacts(run, chapter);
                next = ChapterStep.next(facts.state());
            }
        }
        return chapterLine(run, chapter, facts, applied, failure);
    }

    private static StepFailure<ChapterStep> blockedByProjects(ChapterStep step, List<ProjectOutcome> unpublished) {
        ProjectOutcome first = unpublished.getFirst();
        StepFailure<StartingLineStep> cause = first.failure();
        return new StepFailure<>(step, cause == null ? null : cause.errorCode(),
            "프로젝트 %d개를 공개하지 못해 매칭 차수를 만들지 않았습니다. 첫 실패: %s %s"
                .formatted(unpublished.size(), first.owner(), cause == null ? first.status() : cause.message()));
    }

    private StepFailure<ChapterStep> execute(ChapterStep step, Run run, ChapterRun chapter, ChapterFacts facts) {
        try {
            switch (step) {
                case INSERT_DESIGN_ROUNDS -> finishedDesignWritePort.insertFinishedDesignRounds(chapter.chapterId(),
                    MatchingSchedule.finishedDesign(clock.instant(), deadlineBuffer));
                case PLACE_DESIGNERS -> finishedDesignWritePort.placeMissingDesigners(run.context().gisuId(),
                    MatchingSchedule.designerSelection(facts.round(MatchingType.PLAN_DESIGN, MatchingPhase.FIRST)),
                    facts.missingDesigners());
                case REGISTER_DEVELOPER_ROUNDS -> registerDeveloperRounds(run, chapter);
            }
            return null;
        } catch (RuntimeException e) {
            log.warn("출발선 지부 단계 실패: chapter={}, step={}", chapter.plan().chapter(), step, e);
            return new StepFailure<>(step, SeedFailureCode.of(e), e.getMessage());
        }
    }

    private void registerDeveloperRounds(Run run, ChapterRun chapter) {
        updateProjectMatchingRoundUseCase.saveAll(MatchingSchedule.upcomingDeveloper(clock.instant()).stream()
            .map(round -> CreateProjectMatchingRoundCommand.builder()
                .requesterMemberId(run.superadminId()).chapterId(chapter.chapterId())
                .name(round.name()).type(round.type()).phase(round.phase())
                .startsAt(round.startsAt()).endsAt(round.endsAt()).decisionDeadline(round.decisionDeadline())
                .resultPublishAt(round.resultPublishAt())
                .build())
            .toList());
    }

    private ChapterFacts readFacts(Run run, ChapterRun chapter) {
        StartingLinePlan plan = chapter.plan();
        List<RoundBoard.Row> rounds = listMatchingRoundsPort.listByGisuId(run.context().gisuId()).stream()
            .filter(round -> round.chapterId().equals(chapter.chapterId()))
            .sorted(Comparator.comparing((RoundBoard.Row round) -> round.times().phase()))
            .toList();
        Map<RosterKey, Long> projectIds = new LinkedHashMap<>();
        chapter.outcomes().forEach((owner, outcome) -> {
            if (outcome.projectId() != null) {
                projectIds.put(owner, outcome.projectId());
            }
        });
        Set<Long> withDesigner = seedProjectReadPort.listProjectsWithDesigner(projectIds.values());
        Set<Long> withTeam = seedProjectReadPort.listMembersWithTeam(run.context().gisuId(),
            plan.designers().stream().map(run::memberId).toList());
        List<DesignerPlacement> planned = plan.designerSeats().stream()
            .filter(seat -> projectIds.containsKey(seat.owner()))
            .map(seat -> new DesignerPlacement(projectIds.get(seat.owner()), run.memberId(seat.designer())))
            .toList();
        List<DesignerPlacement> missing = DesignerPlacement.missing(planned, withDesigner, withTeam);
        ChapterState state = new ChapterState(has(rounds, MatchingType.PLAN_DESIGN), missing.size(),
            has(rounds, MatchingType.PLAN_DEVELOPER));
        return new ChapterFacts(state, rounds, missing, projectIds, withDesigner, withTeam);
    }

    private static DesignerLine designerLine(Run run, StartingLinePlan plan, ChapterFacts facts) {
        return new DesignerLine(
            (int) plan.designers().stream().filter(designer -> facts.withTeam().contains(run.memberId(designer)))
                .count(),
            plan.designers().stream().filter(designer -> !facts.withTeam().contains(run.memberId(designer)))
                .map(RosterKey::email).toList(),
            plan.owners().stream()
                .filter(owner -> !facts.projectIds().containsKey(owner)
                    || !facts.withDesigner().contains(facts.projectIds().get(owner)))
                .map(RosterKey::email).toList());
    }

    private static boolean has(List<RoundBoard.Row> rounds, MatchingType type) {
        return rounds.stream().anyMatch(round -> round.type() == type);
    }

    private ChapterLine chapterLine(Run run, ChapterRun chapter, ChapterFacts facts, List<ChapterStep> applied,
                                    StepFailure<ChapterStep> failure) {
        StartingLinePlan plan = chapter.plan();
        Map<ChallengerPart, Integer> totals = new EnumMap<>(ChallengerPart.class);
        RehearsalCast.MATCHING_PARTS.forEach(part -> totals.put(part, 0));
        chapter.quotas().values().forEach(quota -> quota.entries()
            .forEach((part, value) -> totals.merge(part, value, Integer::sum)));
        return new ChapterLine(plan.chapter(), plan.withoutProject().stream().map(RosterKey::email).toList(),
            plan.qaOwners().size(), plan.seededOwners().size(), totals, designerLine(run, plan, facts),
            facts.roundLines(MatchingType.PLAN_DESIGN), facts.roundLines(MatchingType.PLAN_DEVELOPER), applied,
            failure);
    }

    private ProjectOutcome drive(Run run, OwnerJob job) {
        String email = job.owner().email();
        OwnedProject current = run.owned().get(run.ownerId(job));
        List<StartingLineStep> applied = new ArrayList<>();
        for (int attempt = 0; attempt < MAX_PROJECT_STEPS; attempt++) {
            Optional<StartingLineStep> next = StartingLineStep.next(current, job.quota());
            if (next.isEmpty()) {
                break;
            }
            StartingLineStep step = next.get();
            try {
                current = execute(step, current, run, job);
                applied.add(step);
            } catch (RuntimeException e) {
                log.warn("출발선 단계 실패: owner={}, step={}", email, step, e);
                return new ProjectOutcome(job.chapter(), email, job.role(),
                    current == null ? null : current.projectId(), current == null ? null : current.status(), applied,
                    new StepFailure<>(step, SeedFailureCode.of(e), e.getMessage()));
            }
        }
        return new ProjectOutcome(job.chapter(), email, job.role(), current.projectId(), current.status(), applied,
            null);
    }

    private OwnedProject execute(StartingLineStep step, OwnedProject current, Run run, OwnerJob job) {
        RehearsalContext context = run.context();
        Long ownerId = run.ownerId(job);
        Long superadminId = run.superadminId();
        ProjectQuota quota = job.quota();
        return switch (step) {
            case CREATE_DRAFT -> OwnedProject.newDraft(createDraftProjectUseCase.create(
                CreateDraftProjectCommand.builder()
                    .gisuId(context.gisuId()).productOwnerMemberId(ownerId).requesterMemberId(ownerId).build()),
                ownerId);
            case UPDATE_INFO -> {
                updateProjectUseCase.update(UpdateProjectCommand.builder()
                    .projectId(current.projectId()).requesterMemberId(ownerId)
                    .name("%s %s의 프로젝트".formatted(job.role() == Role.QA ? "[QA]" : "[SEED]",
                        context.displayName(job.owner())))
                    .description("매칭 리허설용 프로젝트입니다.")
                    .externalLink(PLAN_LINK.formatted(job.owner().school().value(), job.owner().seq()))
                    .build());
                yield current.withName();
            }
            case UPSERT_FORM -> {
                upsertProjectApplicationFormUseCase.upsert(UpsertApplicationFormCommand.builder()
                    .projectId(current.projectId()).requesterMemberId(ownerId)
                    .description("매칭 리허설용 지원서")
                    .sections(dummyApplicationFormFactory.defaultSections())
                    .build());
                yield current.withForm();
            }
            case SUBMIT -> current.withStatus(submitProjectUseCase.submit(SubmitProjectCommand.builder()
                .projectId(current.projectId()).requesterMemberId(ownerId).build()));
            case SET_QUOTAS -> {
                updatePartQuotasUseCase.update(UpdatePartQuotasCommand.builder()
                    .projectId(current.projectId()).requesterMemberId(superadminId)
                    .entries(quota.entries().entrySet().stream()
                        .map(entry -> UpdatePartQuotasCommand.Entry.builder()
                            .part(entry.getKey()).quota((long) entry.getValue()).build())
                        .toList())
                    .build());
                yield current.withQuotas(quota.entries());
            }
            case PUBLISH -> current.withStatus(publishProjectUseCase.publish(PublishProjectCommand.builder()
                .projectId(current.projectId()).requesterMemberId(superadminId).build()));
        };
    }

    private record Run(RehearsalContext context, Map<String, Long> memberIds, Long superadminId,
                       Map<Long, OwnedProject> owned) {
        Long ownerId(OwnerJob job) {
            return memberId(job.owner());
        }

        Long memberId(RosterKey key) {
            return memberIds.get(key.email());
        }
    }

    private record ChapterRun(StartingLinePlan plan, Long chapterId, Map<RosterKey, ProjectQuota> quotas,
                              Map<RosterKey, ProjectOutcome> outcomes) {
        ChapterRun(StartingLinePlan plan, Long chapterId, Map<RosterKey, ProjectQuota> quotas) {
            this(plan, chapterId, quotas, new LinkedHashMap<>());
        }

        OwnerJob job(RosterKey owner) {
            Role role = plan.qaOwners().contains(owner) ? Role.QA : Role.SEEDED;
            return new OwnerJob(plan.chapter(), owner, quotas.get(owner), role);
        }
    }

    private record OwnerJob(String chapter, RosterKey owner, ProjectQuota quota, Role role) {
    }

    private record ChapterFacts(ChapterState state, List<RoundBoard.Row> rounds,
                                List<DesignerPlacement> missingDesigners, Map<RosterKey, Long> projectIds,
                                Set<Long> withDesigner, Set<Long> withTeam) {
        RoundTimes round(MatchingType type, MatchingPhase phase) {
            return rounds.stream().filter(round -> round.type() == type && round.times().phase() == phase)
                .map(RoundBoard.Row::times).findFirst()
                .orElseThrow(() -> new IllegalStateException(type + " " + phase + " 차수가 없습니다."));
        }

        List<RoundLine> roundLines(MatchingType type) {
            return rounds.stream().filter(round -> round.type() == type)
                .map(round -> RoundLine.from(round.times()))
                .toList();
        }
    }
}
