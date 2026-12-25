package com.umc.product.community.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.umc.product.community.domain.CommunityThread;

import jakarta.persistence.LockModeType;

public interface CommunityThreadRepository extends JpaRepository<CommunityThread, Long> {

    Optional<CommunityThread> findByChatRoomId(Long chatRoomId);

    @Query("select thread.chatRoomId from CommunityThread thread where thread.id = :threadId and thread.deletedAt is null")
    Optional<Long> findActiveChatRoomId(@Param("threadId") Long threadId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select thread from CommunityThread thread where thread.id = :threadId")
    Optional<CommunityThread> findByIdForUpdate(@Param("threadId") Long threadId);

    @Modifying(flushAutomatically = true)
    @Query(value = """
        UPDATE community_thread
        SET last_message_id = :messageId,
            last_message_preview = :preview,
            last_message_sender_member_id = :senderMemberId,
            last_message_created_at = :messageCreatedAt,
            last_activity_at = GREATEST(last_activity_at, :messageCreatedAt),
            updated_at = :now
        WHERE id = :threadId
          AND deleted_at IS NULL
          AND (last_message_id IS NULL OR last_message_id < :messageId)
        """, nativeQuery = true)
    int updateLastMessageIfNewer(
        @Param("threadId") Long threadId,
        @Param("messageId") Long messageId,
        @Param("preview") String preview,
        @Param("senderMemberId") Long senderMemberId,
        @Param("messageCreatedAt") Instant messageCreatedAt,
        @Param("now") Instant now
    );
}
