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

    /**
     * @param reservedForQa 지부 개발 파트 매칭 인원 중 출발선 프로젝트에 나누지 않고 직접 등록 프로젝트 몫으로 남긴 TO
     * @param applied       이번 호출에 실행한 지부 단계
     * @param failedStep    실패한 지부 단계. 다시 부르면 이 단계부터 이어서 한다
     */
    public record ChapterLine(
        String chapter,
        List<String> withoutProject,
        int qaProjects,
        int seededProjects,
        Map<ChallengerPart, Integer> quotaTotals,
        Map<ChallengerPart, Integer> reservedForQa,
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
            reservedForQa = Map.copyOf(reservedForQa);
            designRounds = List.copyOf(designRounds);
            developerRounds = List.copyOf(developerRounds);
            applied = List.copyOf(applied);
        }
    }

    /**
     * @param placed                  팀이 있는 지부 디자이너 수
     * @param teamless                팀이 없는 지부 디자이너 이메일
     * @param projectsWithoutDesigner 디자인 TO가 비어 있는 프로젝트의 PO 이메일
     */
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
