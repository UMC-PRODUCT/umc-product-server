package com.umc.product.recruiting.application.service;

import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.organization.application.port.in.command.ManageSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.recruiting.application.service.RecruitingSettingsRoleSelection.SelectedRole;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsSchoolAccess {

    private final RecruitingSettingsRoleSelection roleSelection;
    private final GetMemberUseCase members;
    private final GetChapterUseCase chapters;
    private final ManageSchoolParticipationUseCase participation;

    public Scope inGisu(Long memberId, Long gisuId, Long challengerRoleId) {
        var role = roleSelection.requireInGisu(memberId, gisuId, challengerRoleId);
        return scope(memberId, role);
    }

    public void requireCentralMemberForWrite(Long memberId, Long gisuId, Long challengerRoleId) {
        RecruitingSettingsRoleSelection.require(
            roleSelection.requireForWrite(memberId, gisuId, challengerRoleId).centralMember());
    }

    private Scope scope(Long memberId, SelectedRole role) {
        Long ownSchoolId = role.chapterPresident()
            ? members.findAllSchoolIdsByIds(Set.of(memberId)).get(memberId)
            : null;
        return new Scope(role, ownSchoolId);
    }

    public void requireEdit(Long memberId, Long gisuId, Long challengerRoleId, Long schoolId) {
        var scope = scope(memberId, roleSelection.requireForWrite(memberId, gisuId, challengerRoleId));
        if (!scope.role().chapterPresident()) {
            RecruitingSettingsRoleSelection.require(scope.canEditSchool(schoolId, null));
            return;
        }
        participation.lockForSettings(gisuId);
        var chapter = chapters.findByGisuAndSchool(gisuId, schoolId);
        RecruitingSettingsRoleSelection.require(chapter.isPresent()
            && scope.canEditSchool(schoolId, chapter.get().id()));
    }

    public record Scope(SelectedRole role, Long ownSchoolId) {

        public boolean canEditSchool(Long schoolId, Long chapterId) {
            return role.centralMember() || (role.schoolAdmin() && Objects.equals(role.organizationId(), schoolId))
                || (role.chapterPresident() && Objects.equals(ownSchoolId, schoolId)
                    && chapterId != null && Objects.equals(role.organizationId(), chapterId));
        }
    }
}
