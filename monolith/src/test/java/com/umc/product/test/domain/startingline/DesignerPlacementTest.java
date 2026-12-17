package com.umc.product.test.domain.startingline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("디자이너 배치 남은 자리")
class DesignerPlacementTest {

    private static final List<DesignerPlacement> PLANNED = List.of(
        new DesignerPlacement(1L, 100L), new DesignerPlacement(2L, 200L), new DesignerPlacement(3L, 300L));

    @Test
    @DisplayName("아무도 배치되지 않았으면 계획한 자리를 모두 넣는다")
    void allMissingAtFirst() {
        assertThat(DesignerPlacement.missing(PLANNED, Set.of(), Set.of())).isEqualTo(PLANNED);
    }

    @Test
    @DisplayName("이미 디자이너가 있는 프로젝트와 이미 팀이 있는 디자이너의 자리는 다시 넣지 않는다")
    void skipsStaffedProjectsAndTeamedDesigners() {
        assertThat(DesignerPlacement.missing(PLANNED, Set.of(1L), Set.of(300L)))
            .containsExactly(new DesignerPlacement(2L, 200L));
        assertThat(DesignerPlacement.missing(PLANNED, Set.of(1L, 2L, 3L), Set.of())).isEmpty();
    }
}
