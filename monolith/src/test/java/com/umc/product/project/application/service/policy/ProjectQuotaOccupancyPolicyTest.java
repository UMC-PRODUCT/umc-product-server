package com.umc.product.project.application.service.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerInfo;
import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.port.out.LoadProjectApplicationPort;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.ProjectApplication;
import com.umc.product.project.domain.ProjectApplicationForm;
import com.umc.product.project.domain.ProjectMatchingRound;
import com.umc.product.project.domain.ProjectMember;
import com.umc.product.project.domain.enums.MatchingPhase;
import com.umc.product.project.domain.enums.MatchingType;
import com.umc.product.project.domain.enums.ProjectApplicationStatus;

@ExtendWith(MockitoExtension.class)
class ProjectQuotaOccupancyPolicyTest {
    @Mock LoadProjectApplicationPort applications;
    @Mock GetChallengerUseCase challengers;
    @InjectMocks ProjectQuotaOccupancyPolicy sut;

    @Test
    void 기존매칭과_현재합격이_겹쳐도_사람별로_한번만_센다() {
        // given
        Instant now = Instant.parse("2026-12-05T03:00:00Z");
        Project project = Project.createDraft(1L, 2L, 3L, 4L, 3L);
        ReflectionTestUtils.setField(project, "id", 5L);
        var round = ProjectMatchingRound.create("1차", null, MatchingType.PLAN_DESIGN, MatchingPhase.FIRST,
            2L, now.minusSeconds(120), now.minusSeconds(60), now.plusSeconds(60), now.plusSeconds(600));
        var form = ProjectApplicationForm.create(project, 10L);
        var first = ProjectApplication.create(form, 11L, 20L, round);
        var second = ProjectApplication.create(form, 12L, 21L, round);
        first.submit();
        second.submit();
        first.applyAutoDecision(ProjectApplicationStatus.APPROVED, 3L);
        second.applyAutoDecision(ProjectApplicationStatus.APPROVED, 3L);
        given(applications.searchProjectApplicationsByProjectIds(any(), any(), eq(null),
            eq(ProjectApplicationStatus.APPROVED), eq(now))).willReturn(List.of(first, second, second));
        given(challengers.batchGetByMemberIdsAndGisuId(any(), eq(1L))).willReturn(Map.of(
            20L, ChallengerInfo.builder().memberId(20L).part(ChallengerPart.DESIGN).build(),
            21L, ChallengerInfo.builder().memberId(21L).part(ChallengerPart.DESIGN).build()));
        var reserved = Map.of(5L, List.of(ProjectMember.create(project, 20L, ChallengerPart.DESIGN, 3L)));

        // when
        var result = sut.minimums(1L, List.of(project), reserved, now);

        // then
        assertThat(result.get(5L).get(ChallengerPart.DESIGN)).isEqualTo(2L);
        assertThat(result.get(5L).get(ChallengerPart.PLAN)).isEqualTo(1L);
    }
}
