package com.umc.product.recruiting.application.service;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleInfo;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerRoleType;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;
import com.umc.product.recruiting.application.port.out.RecruitingSettingsInitializerPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsAccess {

    private final CheckChallengerAuthorityUseCase authority;
    private final ListChallengerRoleUseCase roles;
    private final CheckMemberExistenceUseCase members;
    private final RecruitingSettingsInitializerPort initializers;

    public Set<Long> listStaffGisuIds(Long memberId) {
        if (!members.existsById(memberId)) {
            return Set.of();
        }
        Set<Long> gisuIds = roles.listByMemberId(memberId).stream()
            .map(ChallengerRoleInfo::gisuId)
            .collect(Collectors.toCollection(HashSet::new));
        if (authority.isCentralCoreInAnyGisu(memberId)) {
            gisuIds.addAll(initializers.listInactiveGisuIds(memberId));
        }
        return gisuIds;
    }

    public Scope inGisu(Long memberId, Long gisuId) {
        if (!members.existsById(memberId)) {
            return new Scope(false, false, Set.of(), Set.of());
        }
        boolean core = authority.isCentralCoreInGisu(memberId, gisuId)
            || (initializers.ownsInactiveGisu(memberId, gisuId) && authority.isCentralCoreInAnyGisu(memberId));
        if (core || authority.isCentralMemberInGisu(memberId, gisuId)) {
            return new Scope(core, true, Set.of(), Set.of());
        }
        var scopedRoles = roles.listByMemberIdAndGisuId(memberId, gisuId);
        Set<Long> chapters = scopedRoles.stream()
            .filter(role -> role.roleType() == ChallengerRoleType.CHAPTER_PRESIDENT)
            .map(ChallengerRoleInfo::organizationId).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        Set<Long> schools = scopedRoles.stream().filter(role -> role.roleType().isAtLeastSchoolAdmin())
            .map(ChallengerRoleInfo::organizationId).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        return new Scope(false, false, chapters, schools);
    }

    public static void require(boolean allowed) {
        if (!allowed) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }

    public record Scope(boolean centralCore, boolean centralMember, Set<Long> chapterIds, Set<Long> schoolIds) {

        public boolean isStaff() {
            return centralMember || !chapterIds.isEmpty() || !schoolIds.isEmpty();
        }

        public boolean canEditSchool(Long schoolId, Long chapterId) {
            return centralMember || schoolIds.contains(schoolId)
                || (chapterId != null && chapterIds.contains(chapterId));
        }
    }
}
