package com.umc.product.recruiting.application.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;
import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsRoleSelection {

    private final CheckChallengerAuthorityUseCase authority;
    private final ListChallengerRoleUseCase roles;
    private final CheckMemberExistenceUseCase members;
    private final Optional<RecruitingSettingsInitializerPort> initializers;

    public SelectedRole requireInGisu(Long memberId, Long gisuId, Long challengerRoleId) {
        var selected = select(memberId, gisuId, challengerRoleId);
        require(selected.withinGisu());
        return selected;
    }

    public SelectedRole selectForGlobalSettings(Long memberId, Long challengerRoleId) {
        return select(memberId, null, challengerRoleId);
    }

    public SelectedRole select(Long memberId, Long gisuId, Long challengerRoleId) {
        if (challengerRoleId == null) {
            require(authority.isSuperAdmin(memberId));
            return new SelectedRole(null, null, null, true);
        }
        require(members.existsById(memberId));
        var role = roles.listByMemberId(memberId).stream()
            .filter(candidate -> challengerRoleId.equals(candidate.id()))
            .findFirst()
            .orElseThrow(RecruitingSettingsRoleSelection::denied);
        boolean withinGisu = gisuId != null && (gisuId.equals(role.gisuId())
            || (role.roleType().isAtLeastCentralCore()
                && initializers.filter(port -> port.ownsInactiveGisu(memberId, gisuId)).isPresent()));
        return new SelectedRole(role.roleType(), role.organizationId(), role.gisuId(), withinGisu);
    }

    public static void require(boolean allowed) {
        if (!allowed) {
            throw denied();
        }
    }

    private static AuthorizationDomainException denied() {
        return new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
    }

    public record SelectedRole(ChallengerRoleType type, Long organizationId, Long gisuId, boolean withinGisu) {

        public boolean centralCore() {
            return type == null || type.isAtLeastCentralCore();
        }

        public boolean centralMember() {
            return type == null || type.isAtLeastCentralMember();
        }

        public boolean chapterPresident() {
            return type == ChallengerRoleType.CHAPTER_PRESIDENT;
        }

        public boolean schoolAdmin() {
            return type != null && type.isAtLeastSchoolAdmin();
        }
    }
}
