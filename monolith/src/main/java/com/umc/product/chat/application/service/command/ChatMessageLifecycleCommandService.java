package com.umc.product.chat.application.service.command;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.chat.application.policy.ChatMessagePayloadFingerprint;
import com.umc.product.chat.application.policy.ChatRoomAccessPolicy;
import com.umc.product.chat.application.port.in.command.ChatMessageAttachmentValidation;
import com.umc.product.chat.application.port.in.command.CreateChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.EditChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.TombstoneChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.dto.ChatMessageMutationResult;
import com.umc.product.chat.application.port.in.command.dto.CreateChatMessageCommand;
import com.umc.product.chat.application.port.in.command.dto.EditChatMessageCommand;
import com.umc.product.chat.application.port.in.command.dto.TombstoneChatMessageCommand;
import com.umc.product.chat.application.port.in.query.dto.ChatMessageInfo;
import com.umc.product.chat.application.port.out.LoadChatMemberPort;
import com.umc.product.chat.application.port.out.LoadChatMessageMentionPort;
import com.umc.product.chat.application.port.out.LoadChatMessagePort;
import com.umc.product.chat.application.port.out.LoadChatRoomPort;
import com.umc.product.chat.application.port.out.PublishChatRealtimePort;
import com.umc.product.chat.application.port.out.SaveChatMemberPort;
import com.umc.product.chat.application.port.out.SaveChatMessageMentionPort;
import com.umc.product.chat.application.port.out.SaveChatMessagePort;
import com.umc.product.chat.application.port.out.SaveChatMessageReactionPort;
import com.umc.product.chat.application.service.query.ChatMessageInfoAssembler;
import com.umc.product.chat.domain.ChatMember;
import com.umc.product.chat.domain.ChatMessage;
import com.umc.product.chat.domain.event.ChatMessageCreatedEvent;
import com.umc.product.chat.domain.event.ChatMessageDeletedEvent;
import com.umc.product.chat.domain.event.ChatMessageUpdatedEvent;
import com.umc.product.chat.domain.exception.ChatDomainException;
import com.umc.product.chat.domain.exception.ChatErrorCode;
import com.umc.product.global.event.application.port.out.DomainEventPublisher;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class ChatMessageLifecycleCommandService implements
    CreateChatMessageUseCase,
    EditChatMessageUseCase,
    TombstoneChatMessageUseCase {

    private final SaveChatMessagePort saveChatMessagePort;
    private final LoadChatMessagePort loadChatMessagePort;
    private final LoadChatRoomPort loadChatRoomPort;
    private final LoadChatMemberPort loadChatMemberPort;
    private final SaveChatMemberPort saveChatMemberPort;
    private final LoadChatMessageMentionPort loadChatMessageMentionPort;
    private final SaveChatMessageMentionPort saveChatMessageMentionPort;
    private final SaveChatMessageReactionPort saveChatMessageReactionPort;
    private final ChatRoomAccessPolicy chatRoomAccessPolicy;
    private final ChatMessageInfoAssembler chatMessageInfoAssembler;
    private final PublishChatRealtimePort publishChatRealtimePort;
    private final DomainEventPublisher domainEventPublisher;

    @Override
    public ChatMessageMutationResult create(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation
    ) {
        loadChatRoomPort.getByIdForUpdate(command.roomId());
        return create(command, attachmentValidation, saved -> { }, domainEventPublisher::publish);
    }

    @Override
    public ChatMessageMutationResult createWithRealtimeAfterCommit(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation,
        Consumer<ChatMessageInfo> afterSave
    ) {
        return create(command, attachmentValidation, afterSave, publishChatRealtimePort::publishAfterCommit);
    }

    private ChatMessageMutationResult create(
        CreateChatMessageCommand command,
        ChatMessageAttachmentValidation attachmentValidation,
        Consumer<ChatMessageInfo> afterSave,
        Consumer<ChatMessageCreatedEvent> publishEvent
    ) {
        Objects.requireNonNull(attachmentValidation, "attachmentValidation");
        String payloadFingerprint = ChatMessagePayloadFingerprint.from(command);
        chatRoomAccessPolicy.verifyMember(command.roomId(), command.senderMemberId());
        validateReply(command.roomId(), command.replyToMessageId());
        validateMentions(command.roomId(), command.mentionedMemberIds());

        if (!command.fileMetadataIds().isEmpty()) {
            // 이미 보낸 첨부 메시지의 재시도는 지금 첨부 상태와 상관없이 기존 메시지를 돌려준다.
            Optional<ChatMessage> existing = findExisting(command);
            if (existing.isPresent()) {
                return replay(existing.get(), command, payloadFingerprint);
            }
        }

        attachmentValidation.validate(command);
        Optional<ChatMessage> inserted = saveChatMessagePort.saveIfAbsent(ChatMessage.create(
            command.roomId(),
            command.senderMemberId(),
            command.contentType(),
            command.content(),
            command.fileMetadataIds(),
            command.replyToMessageId(),
            command.clientMessageId(),
            payloadFingerprint
        ));
        if (inserted.isEmpty()) {
            return replay(findExisting(command).orElseThrow(
                () -> new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_NOT_FOUND)
            ), command, payloadFingerprint);
        }

        ChatMessage saved = inserted.get();
        saveChatMessageMentionPort.saveAll(saved.getId(), command.mentionedMemberIds());
        ChatMessageInfo savedInfo = chatMessageInfoAssembler.assemble(saved, command.senderMemberId());
        afterSave.accept(savedInfo);
        saveChatMemberPort.bumpLastReadMessageId(
            command.roomId(),
            command.senderMemberId(),
            saved.getId()
        );
        publishEvent.accept(ChatMessageCreatedEvent.from(saved, command.mentionedMemberIds()));

        return new ChatMessageMutationResult(savedInfo, false);
    }

    @Override
    public ChatMessageMutationResult edit(EditChatMessageCommand command) {
        loadChatRoomPort.getByIdForUpdate(command.roomId());
        chatRoomAccessPolicy.verifyMember(command.roomId(), command.editorMemberId());
        ChatMessage message = loadChatMessagePort.getByIdAndRoomId(command.messageId(), command.roomId());
        if (!message.isAuthoredBy(command.editorMemberId())) {
            throw new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_MUTATION_FORBIDDEN);
        }
        if (!message.editContent(command.content())) {
            return new ChatMessageMutationResult(
                chatMessageInfoAssembler.assemble(message, command.editorMemberId()),
                true
            );
        }

        ChatMessage saved = saveChatMessagePort.save(message);
        List<Long> mentions = loadChatMessageMentionPort.listMemberIdsByMessageId(saved.getId());
        publishChatRealtimePort.publishAfterCommit(ChatMessageUpdatedEvent.from(saved, mentions));
        return new ChatMessageMutationResult(
            chatMessageInfoAssembler.assemble(saved, command.editorMemberId()),
            false
        );
    }

    @Override
    public ChatMessageMutationResult tombstone(TombstoneChatMessageCommand command) {
        loadChatRoomPort.getByIdForUpdate(command.roomId());
        chatRoomAccessPolicy.verifyMember(command.roomId(), command.requesterMemberId());
        ChatMessage message = loadChatMessagePort.getByIdAndRoomId(command.messageId(), command.roomId());
        if (!message.isAuthoredBy(command.requesterMemberId()) && !command.moderator()) {
            throw new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_MUTATION_FORBIDDEN);
        }
        if (!message.tombstone()) {
            return new ChatMessageMutationResult(
                chatMessageInfoAssembler.assemble(message, command.requesterMemberId()),
                true
            );
        }

        ChatMessage saved = saveChatMessagePort.save(message);
        saveChatMessageMentionPort.deleteByMessageId(saved.getId());
        saveChatMessageReactionPort.deleteByMessageId(saved.getId());
        publishChatRealtimePort.publishAfterCommit(ChatMessageDeletedEvent.from(saved));
        return new ChatMessageMutationResult(
            chatMessageInfoAssembler.assemble(saved, command.requesterMemberId()),
            false
        );
    }

    private Optional<ChatMessage> findExisting(CreateChatMessageCommand command) {
        return loadChatMessagePort.findByRoomIdAndSenderMemberIdAndClientMessageId(
            command.roomId(),
            command.senderMemberId(),
            command.clientMessageId()
        );
    }

    private ChatMessageMutationResult replay(
        ChatMessage existing,
        CreateChatMessageCommand command,
        String payloadFingerprint
    ) {
        List<Long> storedMentions = loadChatMessageMentionPort.listMemberIdsByMessageId(existing.getId()).stream()
            .distinct()
            .sorted()
            .toList();
        boolean legacyPayloadMatches = existing.getClientPayloadFingerprint() == null
            && existing.hasCanonicalPayload(
                command.contentType(),
                command.content(),
                command.fileMetadataIds(),
                command.replyToMessageId()
            )
            && storedMentions.equals(command.mentionedMemberIds());
        if (!existing.hasClientPayloadFingerprint(payloadFingerprint) && !legacyPayloadMatches) {
            throw new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_IDEMPOTENCY_CONFLICT);
        }
        return new ChatMessageMutationResult(
            chatMessageInfoAssembler.assemble(existing, command.senderMemberId()),
            true
        );
    }

    private void validateReply(Long roomId, Long replyToMessageId) {
        if (replyToMessageId != null
            && !loadChatMessagePort.existsByIdAndRoomId(replyToMessageId, roomId)) {
            throw new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_INVALID_REPLY_TARGET);
        }
    }

    private void validateMentions(Long roomId, List<Long> mentionedMemberIds) {
        if (mentionedMemberIds.isEmpty()) {
            return;
        }
        Set<Long> activeMembers = new HashSet<>(loadChatMemberPort.listByRoomId(roomId).stream()
            .map(ChatMember::getMemberId)
            .toList());
        if (!activeMembers.containsAll(mentionedMemberIds)) {
            throw new ChatDomainException(ChatErrorCode.CHAT_MESSAGE_INVALID_MENTION);
        }
    }
}
