package com.umc.product.authorization.application.port.in.query.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.umc.product.authorization.domain.RoleAttribute;
import com.umc.product.authorization.domain.SubjectAttributes;
import com.umc.product.authorization.domain.SubjectAttributes.GisuChallengerInfo;
import com.umc.product.authorization.domain.SystemRoleType;
import com.umc.product.challenger.application.port.in.query.dto.ChallengerBasicInfo;
import com.umc.product.member.application.port.in.query.dto.MemberBasicInfo;

import lombok.RequiredArgsConstructor;

/** 일괄 조회한 직책과 시스템 권한으로 회원별 열람 권한 평가에 사용할 주체를 구성한다. */
@RequiredArgsConstructor
public final class MemberReadAccessInfo {

    private final Map<Long, List<RoleAttribute>> rolesByMember;
    private final Set<Long> superAdminIds;

    public Set<Long> staffMemberIds() {
        Set<Long> memberIds = new HashSet<>(rolesByMember.keySet());
        memberIds.addAll(superAdminIds);
        return memberIds;
    }

    public SubjectAttributes subjectFor(MemberBasicInfo member, List<ChallengerBasicInfo> history,
                                        Function<Long, Long> chapterIdByGisu) {
        List<GisuChallengerInfo> memberships = history.stream().map(c -> new GisuChallengerInfo(
            c.gisuId(), chapterIdByGisu.apply(c.gisuId()), c.part(), c.challengerId())).toList();
        return new SubjectAttributes(member.memberId(), member.schoolId(), memberships,
            rolesByMember.getOrDefault(member.memberId(), List.of()),
            superAdminIds.contains(member.memberId()) ? Set.of(SystemRoleType.SUPER_ADMIN) : Set.of());
    }
}
