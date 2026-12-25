package com.umc.product.community.application.port.out.thread.dto;

import java.util.Set;

import com.umc.product.community.domain.enums.CommunityThreadCategory;

/**
 * @param threadIds 이 스레드 중에서만 조회한다. null이면 제한하지 않는다.
 */
public record CommunityThreadListCondition(
    Long requesterMemberId,
    CommunityThreadCategory category,
    Set<Long> threadIds,
    String keyword,
    int offset,
    int limit
) {
}
