package com.umc.product.project.application.service.policy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.project.application.service.query.ProjectQuotaManagementDataLoader;
import com.umc.product.project.domain.Project;
import com.umc.product.project.domain.ProjectPartQuota;
import com.umc.product.project.domain.exception.ProjectDomainException;
import com.umc.product.project.domain.exception.ProjectErrorCode;

@ExtendWith(MockitoExtension.class)
class ProjectQuotaCapacityPolicyTest {
    @Mock ProjectQuotaManagementDataLoader dataLoader;
    @InjectMocks ProjectQuotaCapacityPolicy sut;

    @Test
    void 확정인원과_동일한_배정합계는_허용한다() {
        // given
        snapshot(3L);
        // when & then
        assertThatCode(() -> sut.validate(1L, 2L)).doesNotThrowAnyException();
    }

    @Test
    void 확정인원을_초과하면_거부한다() {
        // given
        snapshot(2L);
        // when & then
        assertThatThrownBy(() -> sut.validate(1L, 2L)).isInstanceOf(ProjectDomainException.class)
            .extracting("baseCode").isEqualTo(ProjectErrorCode.PROJECT_PART_QUOTA_CAPACITY_EXCEEDED);
    }

    @Test
    void 미등록은_영명으로_간주하지_않고_등록을_요청한다() {
        // given
        given(dataLoader.loadApproved(1L, 2L)).willReturn(new ProjectQuotaManagementDataLoader.Snapshot(
            List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of()));
        // when & then
        assertThatThrownBy(() -> sut.validate(1L, 2L)).isInstanceOf(ProjectDomainException.class)
            .extracting("baseCode").isEqualTo(ProjectErrorCode.PROJECT_MATCHING_POPULATION_NOT_CONFIGURED);
    }

    private void snapshot(long designCount) {
        Project project = Project.createDraft(1L, 2L, 3L, 4L, 3L);
        ReflectionTestUtils.setField(project, "id", 5L);
        var counts = Map.of(ChallengerPart.PLAN, 1L, ChallengerPart.DESIGN, designCount,
            ChallengerPart.WEB_PRODUCT_ENGINEER, 0L, ChallengerPart.MOBILE_PRODUCT_ENGINEER, 0L);
        given(dataLoader.loadApproved(1L, 2L)).willReturn(new ProjectQuotaManagementDataLoader.Snapshot(
            List.of(project), Map.of(5L, List.of(ProjectPartQuota.create(project, ChallengerPart.DESIGN, 3L, 3L))),
            Map.of(), Map.of(), counts, Map.of(5L, Map.of(ChallengerPart.PLAN, 1L))));
    }
}
