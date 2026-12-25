package com.umc.product.chat.application.port.in.command;

import com.umc.product.chat.application.port.in.command.dto.ChatMessageMutationResult;
import com.umc.product.chat.application.port.in.command.dto.CreateChatMessageCommand;

public interface CreateChatMessageUseCase {

    ChatMessageMutationResult create(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation
    );

    /**
     * 방 락을 잡지 않고 저장한다. 호출자가 {@code beforeSave}에서 락을 잡고 권한을 다시 확인해
     * 같은 방의 저장과 퇴장이 겹치지 않게 해야 한다.
     *
     * @param beforeSave 모든 검증이 끝난 뒤 저장 직전에 실행할 작업
     */
    ChatMessageMutationResult createWithRealtimeAfterCommit(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation,
        Runnable beforeSave
    );
}
