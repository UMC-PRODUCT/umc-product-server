package com.umc.product.community.application.port.out.thread;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.umc.product.community.domain.CommunityThreadMember;
import com.umc.product.community.domain.enums.CommunityThreadMemberState;

public interface LoadCommunityThreadMemberPort {

    Optional<CommunityThreadMember> findByThreadIdAndMemberId(Long threadId, Long memberId);

    /**
     * 회원의 참여 상태만 조회한다. 엔티티를 만들지 않으므로 항상 DB의 현재 값을 돌려준다.
     */
    Optional<CommunityThreadMemberState> findState(Long threadId, Long memberId);

    Optional<CommunityThreadMember> findByThreadIdAndMemberIdForUpdate(Long threadId, Long memberId);

    List<CommunityThreadMember> listByThreadIdAndMemberIds(Long threadId, Set<Long> memberIds);

    List<CommunityThreadMember> listByThreadId(Long threadId);

    long countActiveByThreadId(Long threadId);
}
