package com.umc.product.project.application.service.policy;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.port.in.query.dto.ProjectPermissionCapabilityInfo;
import com.umc.product.project.application.port.in.query.dto.ProjectPermissionReason;
import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.project.domain.exception.ProjectDomainException;
import com.umc.product.project.domain.exception.ProjectErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProjectQuotaEditPolicy {
    private final ProjectQuotaEditProperties properties;

    public EditWindow evaluate(ChallengerPart part, List<ProjectMatchingRound> rounds, Instant now) {
        var type = MatchingType.fromPart(part).orElse(null);
        var relevant = rounds.stream().filter(round -> type == null || round.getType() == type).toList();
        Instant start = relevant.stream().map(ProjectMatchingRound::getStartsAt).min(Instant::compareTo).orElse(null);
        if (start == null || now.isBefore(start)) {
            return new EditWindow(ProjectPermissionCapabilityInfo.allow(), null);
        }
        // 지원 마감 정각까지는 지원 기간이다. 랜덤 차수에는 지원 기간이 없다.
        boolean applicationOpen = relevant.stream().anyMatch(round -> round.isOpenAt(now));
        boolean matchingOpen = relevant.stream().anyMatch(round -> round.isRandomMatching()
            ? !now.isBefore(round.getStartsAt()) && now.isBefore(round.getEndsAt())
            : now.isAfter(round.getEndsAt()) && !now.isAfter(round.getDecisionDeadline())
                && !round.isAutoDecisionExecuted());
        if (!applicationOpen && matchingOpen) {
            return new EditWindow(ProjectPermissionCapabilityInfo.allow(), null);
        }
        return new EditWindow(
            ProjectPermissionCapabilityInfo.denied(ProjectPermissionReason.PART_QUOTA_MATCHING_IN_PROGRESS), null);
    }

    public void validate(ChallengerPart part, List<ProjectMatchingRound> rounds, Instant now) {
        EditWindow window = evaluate(part, rounds, now);
        if (!window.capability().allowed()) {
            throw new ProjectDomainException(ProjectErrorCode.PROJECT_PART_QUOTA_MATCHING_LOCKED,
                part.getDisplayName() + ": " + window.capability().reason());
        }
    }

    public record EditWindow(ProjectPermissionCapabilityInfo capability, Instant editableAfter) {
    }
}
