package com.umc.product.test.domain.startingline;

import java.util.List;
import java.util.Set;

public record DesignerPlacement(Long projectId, Long designerMemberId) {

    public static List<DesignerPlacement> missing(
        List<DesignerPlacement> planned, Set<Long> projectsWithDesigner, Set<Long> membersWithTeam
    ) {
        return planned.stream()
            .filter(seat -> !projectsWithDesigner.contains(seat.projectId()))
            .filter(seat -> !membersWithTeam.contains(seat.designerMemberId()))
            .toList();
    }
}
