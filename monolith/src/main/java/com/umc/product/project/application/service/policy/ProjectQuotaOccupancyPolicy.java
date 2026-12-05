package com.umc.product.project.application.service.policy;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.port.out.LoadProjectApplicationPort;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.ProjectApplication;
import com.umc.product.project.domain.ProjectMember;
import com.umc.product.project.domain.enums.ProjectApplicationStatus;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProjectQuotaOccupancyPolicy {
    private final LoadProjectApplicationPort loadProjectApplicationPort;
    private final GetChallengerUseCase getChallengerUseCase;

    public Map<Long, Map<ChallengerPart, Long>> minimums(Long gisuId, Collection<Project> projects,
        Map<Long, List<ProjectMember>> reservedMembers, Instant now) {
        if (projects.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<ChallengerPart, Set<Long>>> occupied = new HashMap<>();
        for (Project project : projects) {
            Map<ChallengerPart, Set<Long>> parts = new EnumMap<>(ChallengerPart.class);
            parts.computeIfAbsent(ChallengerPart.PLAN, key -> new HashSet<>()).add(project.getProductOwnerMemberId());
            reservedMembers.getOrDefault(project.getId(), List.of()).forEach(member ->
                parts.computeIfAbsent(member.getPart(), key -> new HashSet<>()).add(member.getMemberId()));
            occupied.put(project.getId(), parts);
        }
        var ids = projects.stream().map(Project::getId).toList();
        List<ProjectApplication> approved = loadProjectApplicationPort.searchProjectApplicationsByProjectIds(
            ids, ids, null, ProjectApplicationStatus.APPROVED, now).stream()
            .filter(application -> !application.getAppliedMatchingRound().isAutoDecisionExecuted()).toList();
        if (!approved.isEmpty()) {
            var challengers = getChallengerUseCase.batchGetByMemberIdsAndGisuId(approved.stream()
                .map(ProjectApplication::getApplicantMemberId).collect(Collectors.toSet()), gisuId);
            for (ProjectApplication application : approved) {
                var part = challengers.get(application.getApplicantMemberId()).part();
                occupied.get(application.getApplicationForm().getProject().getId())
                    .computeIfAbsent(part, key -> new HashSet<>()).add(application.getApplicantMemberId());
            }
        }
        Map<Long, Map<ChallengerPart, Long>> result = new HashMap<>();
        occupied.forEach((id, parts) -> {
            Map<ChallengerPart, Long> counts = new EnumMap<>(ChallengerPart.class);
            parts.forEach((part, members) -> counts.put(part, (long) members.size()));
            result.put(id, counts);
        });
        return result;
    }
}
