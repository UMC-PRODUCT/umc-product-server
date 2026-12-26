package com.umc.product.recruiting.application.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleInfo;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.challenger.application.port.in.query.GetChallengerUseCase;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;
import com.umc.product.organization.application.port.in.command.ManageGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsRoleSelection {

    private final CheckChallengerAuthorityUseCase authority;
    private final ListChallengerRoleUseCase roles;
    private final CheckMemberExistenceUseCase members;
    private final GetChallengerUseCase challengers;
    private final Optional<RecruitingSettingsInitializerPort> initializers;
    private final ManageGisuUseCase gisus;
    private final GetChapterUseCase chapters;

    public SelectedRole requireForWrite(Long memberId, Long gisuId, Long challengerRoleId) {
        // 직책 조회가 기수까지 영속화하므로 초기 설정 대상 여부만 먼저 확인한다.
        boolean initializer = challengerRoleId != null && initializers
            .filter(port -> port.ownsInactiveGisu(memberId, gisuId)).isPresent();
        if (initializer) {
            gisus.lockForSettingsUpdate(gisuId, false);
        }
        var selected = requireInGisu(memberId, gisuId, challengerRoleId);
        require(initializer || selected.gisuId() == null || gisuId.equals(selected.gisuId()));
        return selected;
    }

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
        var role = getSelectedRole(challengerRoleId);
        require(challengers.listBasicByIds(Set.of(role.challengerId())).stream()
            .anyMatch(challenger -> memberId.equals(challenger.memberId())));
        if (role.roleType() == ChallengerRoleType.CHAPTER_PRESIDENT) {
            require(role.organizationId() != null && role.gisuId() != null);
            require(chapters.listByGisuId(role.gisuId()).stream()
                .anyMatch(chapter -> role.organizationId().equals(chapter.id())));
        }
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

    private ChallengerRoleInfo getSelectedRole(Long challengerRoleId) {
        try {
            return roles.getById(challengerRoleId);
        } catch (AuthorizationDomainException | OrganizationDomainException exception) {
            if (exception.getBaseCode() == AuthorizationErrorCode.CHALLENGER_ROLE_NOT_FOUND
                || exception.getBaseCode() == OrganizationErrorCode.GISU_NOT_FOUND) {
                throw denied();
            }
            throw exception;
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
