package com.umc.product.chat.application.port.out;

import java.util.Optional;

import com.umc.product.chat.domain.ChatMessage;

public interface SaveChatMessagePort {

    ChatMessage save(ChatMessage chatMessage);

    /**
     * 같은 방에서 같은 발신자가 같은 clientMessageId로 이미 저장한 메시지가 없을 때만 저장한다.
     *
     * @return 저장한 메시지. 이미 있으면 빈 값
     */
    Optional<ChatMessage> saveIfAbsent(ChatMessage chatMessage);
}
