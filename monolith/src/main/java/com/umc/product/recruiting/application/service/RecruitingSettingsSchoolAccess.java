package com.umc.product.recruiting.application.service;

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
import com.umc.product.organization.application.port.in.command.ManageSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsSchoolAccess {

    private final CheckChallengerAuthorityUseCase authority;
    private final ListChallengerRoleUseCase roles;
    private final CheckMemberExistenceUseCase members;
    private final GetRecruitingGisuDetailV2UseCase gisus;
    private final GetChapterUseCase chapters;
    private final ManageSchoolParticipationUseCase participation;

    public Scope inGisu(Long memberId, Long gisuId) {
        if (!members.existsById(memberId)) {
            return new Scope(false, false, Set.of(), Set.of());
        }
        boolean core = authority.isCentralCoreInGisu(memberId, gisuId);
        if (core || authority.isCentralMemberInGisu(memberId, gisuId)) {
            return new Scope(core, true, Set.of(), Set.of());
        }

        var scopedRoles = roles.listByMemberIdAndGisuId(memberId, gisuId);
        Set<Long> chapterIds = scopedRoles.stream()
            .filter(role -> role.roleType() == ChallengerRoleType.CHAPTER_PRESIDENT)
            .map(ChallengerRoleInfo::organizationId).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        Set<Long> schoolIds = scopedRoles.stream().filter(role -> role.roleType().isAtLeastSchoolAdmin())
            .map(ChallengerRoleInfo::organizationId).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
        if (chapterIds.isEmpty() && schoolIds.isEmpty() && authority.isCentralCoreInAnyGisu(memberId)
            && gisus.getById(gisuId, memberId).canManage()) {
            return new Scope(true, true, Set.of(), Set.of());
        }
        return new Scope(false, false, chapterIds, schoolIds);
    }

    public void requireEdit(Long memberId, Long gisuId, Long schoolId) {
        var scope = inGisu(memberId, gisuId);
        if (scope.centralMember() || scope.schoolIds().contains(schoolId)) {
            return;
        }
        require(!scope.chapterIds().isEmpty());
        participation.lockForSettings(gisuId);
        require(chapters.findByGisuAndSchool(gisuId, schoolId)
            .map(chapter -> scope.chapterIds().contains(chapter.id())).orElse(false));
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
