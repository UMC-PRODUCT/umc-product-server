package com.umc.product.test.domain.startingline;

import java.util.List;
import java.util.Set;

/** 끝난 디자인 매칭에서 프로젝트에 들어간 디자이너 한 명. */
public record DesignerPlacement(Long projectId, Long designerMemberId) {

    /**
     * 아직 넣어야 할 자리. 프로젝트에 이미 디자이너가 있거나 디자이너가 이미 팀이 있으면 그 자리는 건너뛴다. 그래서 다시 불러도
     * 한 사람이 두 팀에 들어가거나 디자인 TO를 넘지 않는다.
     */
    public static List<DesignerPlacement> missing(
        List<DesignerPlacement> planned, Set<Long> projectsWithDesigner, Set<Long> membersWithTeam
    ) {
        return planned.stream()
            .filter(seat -> !projectsWithDesigner.contains(seat.projectId()))
            .filter(seat -> !membersWithTeam.contains(seat.designerMemberId()))
            .toList();
    }
}
