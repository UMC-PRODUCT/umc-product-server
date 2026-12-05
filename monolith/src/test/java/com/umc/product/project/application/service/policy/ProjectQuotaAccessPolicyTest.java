package com.umc.product.project.application.service.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.umc.product.authorization.domain.AuthoritySnapshot;
import com.umc.product.authorization.domain.RoleAttribute;
import com.umc.product.authorization.domain.SystemRoleType;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.common.domain.enums.OrganizationType;
import com.umc.product.project.application.access.ProjectQuotaAccessPolicy;

class ProjectQuotaAccessPolicyTest {
    private final ProjectQuotaAccessPolicy sut = new ProjectQuotaAccessPolicy(null, null, null);

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CHAPTER_PRESIDENT"})
    void 총괄단과_지부장은_소속_범위의_TO를_수정한다(ChallengerRoleType role) {
        // given
        var authority = AuthoritySnapshot.of(1L, 2L, List.of(),
            List.of(new RoleAttribute(role, role.organizationType(), 3L, null, 4L)), Set.of());
        // when & then
        assertThat(sut.canManage(authority, 4L, 3L)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CHAPTER_PRESIDENT"})
    void 다른_기수_TO는_수정할_수_없다(ChallengerRoleType role) {
        var authority = AuthoritySnapshot.of(1L, 2L, List.of(),
            List.of(new RoleAttribute(role, role.organizationType(), 3L, null, 4L)), Set.of());
        assertThat(sut.canManage(authority, 5L, 3L)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_PRESIDENT", "CENTRAL_VICE_PRESIDENT", "CHAPTER_PRESIDENT"})
    void 총괄단만_소속_기수의_다른_지부_TO를_수정한다(ChallengerRoleType role) {
        var authority = AuthoritySnapshot.of(1L, 2L, List.of(),
            List.of(new RoleAttribute(role, role.organizationType(), 3L, null, 4L)), Set.of());
        assertThat(sut.canManage(authority, 4L, 9L)).isEqualTo(role != ChallengerRoleType.CHAPTER_PRESIDENT);
    }

    @ParameterizedTest
    @EnumSource(value = ChallengerRoleType.class,
        names = {"CENTRAL_OPERATING_TEAM_MEMBER", "CENTRAL_EDUCATION_TEAM_MEMBER"})
    void 중앙_일반_운영진은_TO를_수정할_수_없다(ChallengerRoleType role) {
        var authority = AuthoritySnapshot.of(1L, 2L, List.of(),
            List.of(new RoleAttribute(role, OrganizationType.CENTRAL, 3L, null, 4L)), Set.of());
        assertThat(sut.canManage(authority, 4L, 3L)).isFalse();
    }

    @Test
    void 슈퍼어드민은_기수와_지부에_관계없이_TO를_수정한다() {
        // given
        var authority = AuthoritySnapshot.of(1L, 2L, List.of(), List.of(), Set.of(SystemRoleType.SUPER_ADMIN));
        // when & then
        assertThat(sut.canManage(authority, 4L, 3L)).isTrue();
    }
}
