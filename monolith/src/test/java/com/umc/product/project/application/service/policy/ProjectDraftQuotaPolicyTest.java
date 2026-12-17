package com.umc.product.project.application.service.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.umc.product.authorization.domain.RoleAttribute;
import com.umc.product.authorization.domain.SubjectAttributes;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.project.domain.Project;

class ProjectDraftQuotaPolicyTest {
    private final ProjectDraftQuotaPolicy sut = new ProjectDraftQuotaPolicy();

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CHAPTER_PRESIDENT"})
    void 초안_TO도_역할의_기수와_지부_범위를_검사한다(ChallengerRoleType role) {
        // given
        var subject = SubjectAttributes.builder().memberId(1L)
            .roleAttributes(List.of(new RoleAttribute(role, role.organizationType(), 3L, null, 4L))).build();
        var own = Project.createDraft(4L, 3L, 2L, 5L, 2L);
        var otherChapter = Project.createDraft(4L, 9L, 2L, 5L, 2L);
        var otherGisu = Project.createDraft(8L, 3L, 2L, 5L, 2L);

        // when & then
        assertThat(sut.canEdit(own, subject)).isTrue();
        assertThat(sut.canEdit(otherChapter, subject)).isEqualTo(role != ChallengerRoleType.CHAPTER_PRESIDENT);
        assertThat(sut.canEdit(otherGisu, subject)).isFalse();
    }
}
