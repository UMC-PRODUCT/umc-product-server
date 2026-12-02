package com.umc.product.test.application.port.in.command.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.ProjectStatus;
import com.umc.product.test.domain.startingline.ChapterStep;
import com.umc.product.test.domain.startingline.StartingLineStep;

public record StartingLineResult(List<ChapterLine> chapters, List<ProjectOutcome> projects) {
    public StartingLineResult {
        chapters = List.copyOf(chapters);
        projects = List.copyOf(projects);
    }

    public record ChapterLine(
        String chapter,
        List<String> withoutProject,
        int qaProjects,
        int seededProjects,
        Map<ChallengerPart, Integer> quotaTotals,
        Map<ChallengerPart, Integer> reservedForDirectRegistration,
        DesignerLine designers,
        List<RoundLine> designRounds,
        List<RoundLine> developerRounds,
        List<ChapterStep> applied,
        ChapterStep failedStep,
        String errorCode,
        String message
    ) {
        public ChapterLine {
            withoutProject = List.copyOf(withoutProject);
            quotaTotals = Map.copyOf(quotaTotals);
            reservedForDirectRegistration = Map.copyOf(reservedForDirectRegistration);
            designRounds = List.copyOf(designRounds);
            developerRounds = List.copyOf(developerRounds);
            applied = List.copyOf(applied);
        }
    }

    public record DesignerLine(int placed, List<String> teamless, List<String> projectsWithoutDesigner) {
        public DesignerLine {
            teamless = List.copyOf(teamless);
            projectsWithoutDesigner = List.copyOf(projectsWithoutDesigner);
        }
    }

    public record RoundLine(
        Long roundId,
        MatchingPhase phase,
        Instant startsAt,
        Instant endsAt,
        Instant decisionDeadline,
        Instant resultPublishAt,
        boolean published
    ) {
    }

    public record ProjectOutcome(
        String chapter,
        String owner,
        Role role,
        Long projectId,
        ProjectStatus status,
        List<StartingLineStep> applied,
        StartingLineStep failedStep,
        String errorCode,
        String message
    ) {
        public ProjectOutcome {
            applied = List.copyOf(applied);
        }
    }

    public enum Role {
        QA,
        SEEDED
    }
}
