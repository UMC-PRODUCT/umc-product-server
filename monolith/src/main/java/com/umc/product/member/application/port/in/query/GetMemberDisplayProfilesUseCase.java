package com.umc.product.member.application.port.in.query;

import java.util.Map;
import java.util.Set;

import com.umc.product.member.application.port.in.query.dto.MemberDisplayProfileInfo;

public interface GetMemberDisplayProfilesUseCase {
    Map<Long, MemberDisplayProfileInfo> findDisplayProfilesByIds(Set<Long> memberIds);
}
