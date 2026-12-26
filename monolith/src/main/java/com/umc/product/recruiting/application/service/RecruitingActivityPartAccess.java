package com.umc.product.recruiting.application.service;

import org.springframework.stereotype.Component;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingActivityPartInfo;
import com.umc.product.recruiting.application.port.out.RecruitingActivityPartPort;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingActivityPartAccess {

    private final RecruitingSettingsRoleSelection roleSelection;
    private final RecruitingActivityPartPort activityParts;

    public Access require(Long memberId, Long gisuId, Long roleId, Long partId, boolean write) {
        var role = write
            ? roleSelection.requireForWrite(memberId, gisuId, roleId)
            : roleSelection.requireInGisu(memberId, gisuId, roleId);
        RecruitingSettingsRoleSelection.require(role.centralMember() || (!write && (role.chapterPresident() || role.schoolAdmin())));
        var part = activityParts.findByGisuIdAndPartId(gisuId, partId)
            .orElseThrow(() -> new RecruitingDomainException(RecruitingErrorCode.ACTIVITY_PART_NOT_FOUND));
        return new Access(part, role.centralMember());
    }

    public record Access(RecruitingActivityPartInfo part, boolean canEdit) {
    }
}
