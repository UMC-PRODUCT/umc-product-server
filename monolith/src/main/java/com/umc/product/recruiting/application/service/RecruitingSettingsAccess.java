package com.umc.product.recruiting.application.service;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.authorization.application.port.in.query.ListChallengerRoleUseCase;
import com.umc.product.authorization.application.port.in.query.dto.ChallengerRoleInfo;
import com.umc.product.member.application.port.in.query.CheckMemberExistenceUseCase;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingSettingsAccess {

    private final ListChallengerRoleUseCase roles;
    private final CheckMemberExistenceUseCase members;

    public Set<Long> listStaffGisuIds(Long memberId) {
        if (!members.existsById(memberId)) {
            return Set.of();
        }
        return roles.listByMemberId(memberId).stream()
            .map(ChallengerRoleInfo::gisuId)
            .collect(Collectors.toUnmodifiableSet());
    }

}
