package com.umc.product.community.application.port.out.thread;

import java.util.Optional;

import com.umc.product.community.domain.CommunityThread;

public interface LoadCommunityThreadPort {

    Optional<CommunityThread> findById(Long threadId);

    /**
     * 삭제되지 않은 스레드의 채팅방 ID만 조회한다. 엔티티를 만들지 않으므로 뒤에 락을 잡고 읽을 때 옛 값이 남지 않는다.
     */
    Optional<Long> findActiveChatRoomId(Long threadId);

    Optional<CommunityThread> findByIdForUpdate(Long threadId);

    Optional<CommunityThread> findByChatRoomId(Long chatRoomId);
}
