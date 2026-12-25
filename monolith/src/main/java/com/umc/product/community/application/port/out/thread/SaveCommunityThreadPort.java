package com.umc.product.community.application.port.out.thread;

import java.time.Instant;

import com.umc.product.community.domain.CommunityThread;

public interface SaveCommunityThreadPort {

    CommunityThread save(CommunityThread thread);

    /**
     * 저장된 마지막 메시지보다 새 메시지일 때만 마지막 메시지와 활동 시각을 갱신한다. 다른 컬럼은 건드리지 않는다.
     *
     * @return 갱신했으면 true. 더 새로운 메시지가 이미 있거나 스레드가 삭제됐으면 false
     */
    boolean updateLastMessageIfNewer(
        Long threadId,
        Long messageId,
        String preview,
        Long senderMemberId,
        Instant messageCreatedAt
    );
}
