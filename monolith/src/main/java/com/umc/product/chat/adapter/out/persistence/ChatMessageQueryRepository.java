package com.umc.product.chat.adapter.out.persistence;

import static com.umc.product.chat.domain.QChatMessage.chatMessage;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.umc.product.chat.domain.ChatMessage;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ChatMessageQueryRepository {

    private final JPAQueryFactory queryFactory;

    /**
     * 방 단위 메시지 내역을 최신순으로 커서 페이지네이션 조회한다.
     */
    public List<ChatMessage> listByRoomId(Long roomId, Long cursorId, int size) {
        return queryFactory.selectFrom(chatMessage)
            .where(
                chatMessage.roomId.eq(roomId),
                cursorLt(cursorId)
            )
            .orderBy(chatMessage.id.desc())
            .limit(size)
            .fetch();
    }

    /**
     * 각 방의 마지막 메시지를 조회한다.
     * <p>
     * 1) 방별 최대 메시지 id를 집계한 뒤, 2) 해당 id들의 메시지를 조회한다. 방 개수와 무관하게 쿼리 2회.
     */
    public List<ChatMessage> listLatestPerRoom(List<Long> roomIds) {
        if (roomIds == null || roomIds.isEmpty()) {
            return List.of();
        }

        List<Long> latestMessageIds = queryFactory
            .select(chatMessage.id.max())
            .from(chatMessage)
            .where(chatMessage.roomId.in(roomIds))
            .groupBy(chatMessage.roomId)
            .fetch();

        if (latestMessageIds.isEmpty()) {
            return List.of();
        }

        return queryFactory.selectFrom(chatMessage)
            .where(chatMessage.id.in(latestMessageIds))
            .fetch();
    }

    private BooleanExpression cursorLt(Long cursorId) {
        return cursorId != null ? chatMessage.id.lt(cursorId) : null;
    }
}
