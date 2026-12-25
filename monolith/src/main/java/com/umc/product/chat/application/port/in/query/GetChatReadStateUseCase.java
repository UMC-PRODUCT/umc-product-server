package com.umc.product.chat.application.port.in.query;

import java.util.List;
import java.util.Map;

/**
 * 소비 도메인이 소유한 채팅방 id 집합에 대해 멤버의 읽음 상태를 조회한다. 멤버가 참여 중이 아닌 방은 결과에 포함하지 않는다.
 */
public interface GetChatReadStateUseCase {

    /**
     * 방별 안 읽은 메시지 수. 방마다 최대 100개까지만 세며, 안 읽은 메시지가 없는 방은 포함하지 않는다.
     */
    Map<Long, Long> countUnreadByRoomIds(Long memberId, List<Long> roomIds);

    /**
     * 방별 마지막으로 읽은 메시지 id. 아직 읽은 메시지가 없으면 0이다.
     */
    Map<Long, Long> findLastReadMessageIdsByRoomIds(Long memberId, List<Long> roomIds);
}
