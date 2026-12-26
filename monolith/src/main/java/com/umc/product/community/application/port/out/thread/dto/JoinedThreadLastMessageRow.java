package com.umc.product.community.application.port.out.thread.dto;

/**
 * 회원이 참여 중인 스레드의 마지막 메시지 위치. 안 읽은 스레드를 고를 때 사용한다.
 */
public record JoinedThreadLastMessageRow(
    Long threadId,
    Long chatRoomId,
    Long lastMessageId
) {
}
