package com.umc.product.chat.application.port.in.command;

import java.util.function.Consumer;

import com.umc.product.chat.application.port.in.command.dto.ChatMessageMutationResult;
import com.umc.product.chat.application.port.in.command.dto.CreateChatMessageCommand;
import com.umc.product.chat.application.port.in.query.dto.ChatMessageInfo;

public interface CreateChatMessageUseCase {

    ChatMessageMutationResult create(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation
    );

    /**
     * 방 락을 잡지 않고 저장한다. 같은 방의 저장 순서와 커밋 순서는 다를 수 있다.
     *
     * @param afterSave 메시지를 새로 저장한 뒤, 발신자의 읽음 위치를 갱신하기 전에 실행할 작업.
     *                  방 행을 갱신한다면 여기서 해야 퇴장, 강퇴와 잠금 순서(방, 회원)가 같아져 데드락이 없다.
     *                  예외를 던지면 저장도 함께 취소된다.
     */
    ChatMessageMutationResult createWithRealtimeAfterCommit(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation,
        Consumer<ChatMessageInfo> afterSave
    );
}
