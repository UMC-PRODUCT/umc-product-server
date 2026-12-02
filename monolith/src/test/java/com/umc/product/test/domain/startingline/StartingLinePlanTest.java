package com.umc.product.test.domain.startingline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.umc.product.test.domain.roster.RosterKey;
import com.umc.product.test.domain.startingline.StartingLinePlan.DesignerSeat;

@DisplayName("출발선 지부 계획의 디자이너 짝")
class StartingLinePlanTest {

    private static final RosterKey QA_OWNER = RosterKey.of("cau", 1);
    private static final RosterKey SEEDED_OWNER = RosterKey.of("cau", 2);
    private static final RosterKey LAST_OWNER = RosterKey.of("cau", 3);
    private static final RosterKey FIRST_DESIGNER = RosterKey.of("cau", 10);
    private static final RosterKey SECOND_DESIGNER = RosterKey.of("cau", 11);

    @Test
    @DisplayName("디자이너가 모자라면 앞 PO부터 채우고 뒤 PO 프로젝트의 디자인 TO는 비워 둔다")
    void shortOfDesignersLeavesLastProjectsUnfilled() {
        StartingLinePlan plan = new StartingLinePlan("쿼카", List.of(), List.of(QA_OWNER),
            List.of(SEEDED_OWNER, LAST_OWNER), List.of(FIRST_DESIGNER));

        assertThat(plan.designerSeats()).containsExactly(new DesignerSeat(QA_OWNER, FIRST_DESIGNER));
        assertThat(plan.ownersWithoutDesigner()).containsExactly(SEEDED_OWNER, LAST_OWNER);
        assertThat(plan.teamlessDesigners()).isEmpty();
    }

    @Test
    @DisplayName("디자이너가 남으면 명단 뒤쪽 디자이너가 팀 없이 남는다")
    void extraDesignersStayTeamless() {
        StartingLinePlan plan = new StartingLinePlan("쿼카", List.of(), List.of(QA_OWNER), List.of(),
            List.of(FIRST_DESIGNER, SECOND_DESIGNER));

        assertThat(plan.designerSeats()).containsExactly(new DesignerSeat(QA_OWNER, FIRST_DESIGNER));
        assertThat(plan.teamlessDesigners()).containsExactly(SECOND_DESIGNER);
        assertThat(plan.ownersWithoutDesigner()).isEmpty();
    }
}
