package com.umc.product.chat.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.umc.product.chat.domain.ChatMessage;

public interface ChatMessageJpaRepository extends JpaRepository<ChatMessage, Long> {

    Optional<ChatMessage> findByIdAndRoomId(Long id, Long roomId);

    boolean existsByIdAndRoomId(Long id, Long roomId);

    Optional<ChatMessage> findByRoomIdAndSenderMemberIdAndClientMessageId(
        Long roomId,
        Long senderMemberId,
        UUID clientMessageId
    );

    /**
     * 멤버가 마지막으로 읽은 위치 뒤의 메시지를 방마다 최대 100개까지만 센다. 퇴장 기록은 스레드의 마지막 메시지로 남지 않으므로 안 읽은 수에서도 제외한다.
     */
    @Query(value = """
        SELECT cm.room_id AS roomId, unread.cnt AS unreadCount
          FROM chat_member cm
         CROSS JOIN LATERAL (
               SELECT count(*) AS cnt
                 FROM (SELECT 1
                         FROM chat_message m
                        WHERE m.room_id = cm.room_id
                          AND m.id > COALESCE(cm.last_read_message_id, 0)
                          AND m.content_type NOT IN ('MEMBER_LEFT', 'MEMBER_KICKED')
                        ORDER BY m.id DESC
                        LIMIT 100) capped
               ) unread
         WHERE cm.member_id = :memberId
           AND cm.room_id IN (:roomIds)
           AND unread.cnt > 0
        """, nativeQuery = true)
    List<UnreadCountRow> countUnreadByRooms(
        @Param("memberId") Long memberId,
        @Param("roomIds") List<Long> roomIds
    );

    interface UnreadCountRow {

        Long getRoomId();

        Long getUnreadCount();
    }
}
