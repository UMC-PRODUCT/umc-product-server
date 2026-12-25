package com.umc.product.community.application.service.message;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.chat.application.port.in.command.CreateChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.EditChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.ManageChatMessageReactionUseCase;
import com.umc.product.chat.application.port.in.command.TombstoneChatMessageUseCase;
import com.umc.product.chat.application.port.in.command.UpdateChatReadUseCase;
import com.umc.product.chat.application.port.in.command.dto.ChangeChatMessageReactionCommand;
import com.umc.product.chat.application.port.in.command.dto.ChatMessageMutationResult;
import com.umc.product.chat.application.port.in.command.dto.ChatReactionMutationResult;
import com.umc.product.chat.application.port.in.command.dto.ChatReadMutationResult;
import com.umc.product.chat.application.port.in.command.dto.CreateChatMessageCommand;
import com.umc.product.chat.application.port.in.command.dto.EditChatMessageCommand;
import com.umc.product.chat.application.port.in.command.dto.TombstoneChatMessageCommand;
import com.umc.product.chat.application.port.in.command.dto.UpdateChatReadCommand;
import com.umc.product.chat.application.port.in.query.dto.ChatMessageInfo;
import com.umc.product.chat.application.port.in.query.dto.ChatReactionInfo;
import com.umc.product.chat.domain.MessageContentType;
import com.umc.product.community.application.event.CommunityThreadMentionedEvent;
import com.umc.product.community.application.event.CommunityThreadMessageCreatedEvent;
import com.umc.product.community.application.policy.CommunityThreadMessagePolicy;
import com.umc.product.community.application.port.in.command.thread.message.CreateCommunityThreadMessageUseCase;
import com.umc.product.community.application.port.in.command.thread.message.EditCommunityThreadMessageUseCase;
import com.umc.product.community.application.port.in.command.thread.message.ManageCommunityThreadMessageReactionUseCase;
import com.umc.product.community.application.port.in.command.thread.message.TombstoneCommunityThreadMessageUseCase;
import com.umc.product.community.application.port.in.command.thread.message.UpdateCommunityThreadReadUseCase;
import com.umc.product.community.application.port.in.command.thread.message.dto.ChangeCommunityThreadMessageReactionCommand;
import com.umc.product.community.application.port.in.command.thread.message.dto.CreateCommunityThreadMessageCommand;
import com.umc.product.community.application.port.in.command.thread.message.dto.EditCommunityThreadMessageCommand;
import com.umc.product.community.application.port.in.command.thread.message.dto.TombstoneCommunityThreadMessageCommand;
import com.umc.product.community.application.port.in.command.thread.message.dto.UpdateCommunityThreadReadCommand;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadMessageInfo;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadMessageMutationInfo;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadMessageType;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadReactionInfo;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadReactionMutationInfo;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadReadMutationInfo;
import com.umc.product.community.application.port.out.thread.LoadCommunityThreadMemberPort;
import com.umc.product.community.application.port.out.thread.LoadCommunityThreadPort;
import com.umc.product.community.application.port.out.thread.SaveCommunityThreadPort;
import com.umc.product.community.domain.CommunityThread;
import com.umc.product.community.domain.CommunityThreadMember;
import com.umc.product.community.domain.enums.CommunityThreadMemberRole;
import com.umc.product.community.domain.enums.CommunityThreadMemberState;
import com.umc.product.community.domain.exception.CommunityDomainException;
import com.umc.product.community.domain.exception.CommunityErrorCode;
import com.umc.product.global.event.application.port.out.DomainEventPublisher;
import com.umc.product.global.event.domain.DomainEvent;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class CommunityThreadMessageCommandService implements
    CreateCommunityThreadMessageUseCase,
    EditCommunityThreadMessageUseCase,
    TombstoneCommunityThreadMessageUseCase,
    ManageCommunityThreadMessageReactionUseCase,
    UpdateCommunityThreadReadUseCase {

    private final LoadCommunityThreadPort loadThreadPort;
    private final LoadCommunityThreadMemberPort loadThreadMemberPort;
    private final SaveCommunityThreadPort saveThreadPort;
    private final CreateChatMessageUseCase createChatMessageUseCase;
    private final EditChatMessageUseCase editChatMessageUseCase;
    private final TombstoneChatMessageUseCase tombstoneChatMessageUseCase;
    private final ManageChatMessageReactionUseCase reactionUseCase;
    private final UpdateChatReadUseCase updateChatReadUseCase;
    private final CommunityThreadMessagePolicy messagePolicy;
    private final CommunityThreadMessageInfoAssembler infoAssembler;
    private final DomainEventPublisher domainEventPublisher;

    @Override
    public CommunityThreadMessageMutationInfo create(CreateCommunityThreadMessageCommand command) {
        Long threadId = command.threadId();
        // 락 전에는 값만 조회한다. 엔티티로 읽으면 락을 잡은 뒤에도 옛 상태가 남는다.
        Long chatRoomId = loadThreadPort.findActiveChatRoomId(threadId)
            .orElseThrow(() -> new CommunityDomainException(CommunityErrorCode.THREAD_NOT_FOUND));
        verifyActiveMember(threadId, command.senderMemberId());
        CreateChatMessageCommand chatCommand = new CreateChatMessageCommand(
            chatRoomId,
            command.senderMemberId(),
            command.clientMessageId(),
            toChatType(command.type()),
            command.content(),
            command.fileMetadataIds(),
            command.mentionedMemberIds(),
            command.replyToMessageId()
        );
        messagePolicy.validateCreate(chatCommand);
        AtomicReference<CommunityThread> lockedThread = new AtomicReference<>();
        ChatMessageMutationResult result = createChatMessageUseCase.createWithRealtimeAfterCommit(
            chatCommand,
            messagePolicy::validateAttachments,
            () -> {
                lockedThread.set(loadLockedThread(threadId));
                verifyActiveMember(threadId, command.senderMemberId());
            }
        );
        CommunityThreadMessageInfo message = infoAssembler.assemble(
            threadId, result.message(), command.senderMemberId()
        );
        if (result.deduplicated()) {
            return new CommunityThreadMessageMutationInfo(message, true);
        }

        CommunityThread thread = lockedThread.get();
        ChatMessageInfo created = result.message();
        thread.updateLastMessage(
            created.messageId(),
            created.content(),
            created.senderMemberId(),
            created.createdAt()
        );
        saveThreadPort.save(thread);

        List<Long> mentionedMemberIds = activeMentions(threadId, command);
        DomainEvent createdFact = CommunityThreadMessageCreatedEvent.of(
            threadId,
            created.messageId(),
            command.senderMemberId()
        );
        List<? extends DomainEvent> facts = mentionedMemberIds.isEmpty()
            ? List.of(createdFact)
            : List.of(
                createdFact,
                CommunityThreadMentionedEvent.of(
                    threadId,
                    created.messageId(),
                    command.senderMemberId(),
                    mentionedMemberIds
                )
            );
        domainEventPublisher.publishAll(facts);
        return new CommunityThreadMessageMutationInfo(message, false);
    }

    @Override
    public CommunityThreadMessageMutationInfo edit(EditCommunityThreadMessageCommand command) {
        CommunityThread thread = loadLockedThread(command.threadId());
        loadActiveMember(thread.getId(), command.requesterMemberId());
        messagePolicy.validateEdit(command.content());
        ChatMessageMutationResult result = editChatMessageUseCase.edit(new EditChatMessageCommand(
            thread.getChatRoomId(),
            command.messageId(),
            command.requesterMemberId(),
            command.content()
        ));
        CommunityThreadMessageInfo message = infoAssembler.assemble(
            thread.getId(), result.message(), command.requesterMemberId()
        );
        refreshLastMessageProjection(thread, result);
        return new CommunityThreadMessageMutationInfo(message, result.deduplicated());
    }

    @Override
    public CommunityThreadMessageMutationInfo tombstone(
        TombstoneCommunityThreadMessageCommand command
    ) {
        CommunityThread thread = loadLockedThread(command.threadId());
        CommunityThreadMember requester = loadActiveMember(
            thread.getId(),
            command.requesterMemberId()
        );
        boolean moderator = requester.getRole() == CommunityThreadMemberRole.OWNER
            || requester.getRole() == CommunityThreadMemberRole.ADMIN;
        ChatMessageMutationResult result = tombstoneChatMessageUseCase.tombstone(
            new TombstoneChatMessageCommand(
                thread.getChatRoomId(),
                command.messageId(),
                command.requesterMemberId(),
                moderator
            )
        );
        CommunityThreadMessageInfo message = infoAssembler.assemble(
            thread.getId(), result.message(), command.requesterMemberId()
        );
        refreshLastMessageProjection(thread, result);
        return new CommunityThreadMessageMutationInfo(message, result.deduplicated());
    }

    @Override
    public CommunityThreadReactionMutationInfo add(
        ChangeCommunityThreadMessageReactionCommand command
    ) {
        CommunityThread thread = loadThread(command.threadId());
        loadActiveMember(thread.getId(), command.memberId());
        return toCommunityResult(reactionUseCase.add(toChatCommand(thread, command)));
    }

    @Override
    public CommunityThreadReactionMutationInfo remove(
        ChangeCommunityThreadMessageReactionCommand command
    ) {
        CommunityThread thread = loadThread(command.threadId());
        loadActiveMember(thread.getId(), command.memberId());
        return toCommunityResult(reactionUseCase.remove(toChatCommand(thread, command)));
    }

    @Override
    public CommunityThreadReadMutationInfo update(UpdateCommunityThreadReadCommand command) {
        CommunityThread thread = loadThread(command.threadId());
        loadActiveMember(thread.getId(), command.memberId());
        ChatReadMutationResult result = updateChatReadUseCase.update(new UpdateChatReadCommand(
            thread.getChatRoomId(),
            command.memberId(),
            command.lastReadMessageId()
        ));
        return new CommunityThreadReadMutationInfo(
            thread.getId(),
            result.memberId(),
            result.lastReadMessageId(),
            result.deduplicated()
        );
    }

    /**
     * 멘션 대상 중 지금 참여 중인 회원만 남긴다. 멘션이 없으면 회원 목록을 조회하지 않는다.
     */
    private List<Long> activeMentions(Long threadId, CreateCommunityThreadMessageCommand command) {
        if (command.mentionedMemberIds().isEmpty()) {
            return List.of();
        }
        Set<Long> recipients = loadThreadMemberPort.listByThreadId(threadId).stream()
            .filter(CommunityThreadMember::isActive)
            .map(CommunityThreadMember::getMemberId)
            .filter(memberId -> !memberId.equals(command.senderMemberId()))
            .collect(Collectors.toSet());
        return command.mentionedMemberIds().stream()
            .filter(recipients::contains)
            .toList();
    }

    private CommunityThread loadThread(Long threadId) {
        return loadThreadPort.findById(threadId)
            .filter(thread -> !thread.isDeleted())
            .orElseThrow(() -> new CommunityDomainException(CommunityErrorCode.THREAD_NOT_FOUND));
    }

    private CommunityThread loadLockedThread(Long threadId) {
        CommunityThread thread = loadThreadPort.findByIdForUpdate(threadId)
            .orElseThrow(() -> new CommunityDomainException(CommunityErrorCode.THREAD_NOT_FOUND));
        if (thread.isDeleted()) {
            throw new CommunityDomainException(CommunityErrorCode.THREAD_NOT_FOUND);
        }
        return thread;
    }

    private void verifyActiveMember(Long threadId, Long memberId) {
        CommunityThreadMemberState state = loadThreadMemberPort.findState(threadId, memberId)
            .orElseThrow(() -> new CommunityDomainException(CommunityErrorCode.THREAD_MEMBER_NOT_FOUND));
        if (state != CommunityThreadMemberState.ACTIVE) {
            throw new CommunityDomainException(CommunityErrorCode.THREAD_ACCESS_DENIED);
        }
    }

    private CommunityThreadMember loadActiveMember(Long threadId, Long memberId) {
        CommunityThreadMember member = loadThreadMemberPort
            .findByThreadIdAndMemberId(threadId, memberId)
            .orElseThrow(() -> new CommunityDomainException(
                CommunityErrorCode.THREAD_MEMBER_NOT_FOUND
            ));
        if (!member.isActive()) {
            throw new CommunityDomainException(CommunityErrorCode.THREAD_ACCESS_DENIED);
        }
        return member;
    }

    private void refreshLastMessageProjection(
        CommunityThread thread,
        ChatMessageMutationResult result
    ) {
        ChatMessageInfo message = result.message();
        if (result.deduplicated() || !Objects.equals(thread.getLastMessageId(), message.messageId())) {
            return;
        }
        thread.updateLastMessage(
            message.messageId(),
            message.content(),
            message.senderMemberId(),
            message.createdAt()
        );
        saveThreadPort.save(thread);
    }

    private ChangeChatMessageReactionCommand toChatCommand(
        CommunityThread thread,
        ChangeCommunityThreadMessageReactionCommand command
    ) {
        return new ChangeChatMessageReactionCommand(
            thread.getChatRoomId(),
            command.messageId(),
            command.memberId(),
            command.emoji()
        );
    }

    private CommunityThreadReactionMutationInfo toCommunityResult(
        ChatReactionMutationResult result
    ) {
        List<CommunityThreadReactionInfo> reactions = result.reactions().stream()
            .map(this::toCommunityReaction)
            .toList();
        return new CommunityThreadReactionMutationInfo(
            result.messageId(),
            reactions,
            result.deduplicated()
        );
    }

    private CommunityThreadReactionInfo toCommunityReaction(ChatReactionInfo reaction) {
        return new CommunityThreadReactionInfo(
            reaction.emoji(),
            reaction.count(),
            reaction.reactedByMe()
        );
    }

    private MessageContentType toChatType(CommunityThreadMessageType type) {
        return switch (type) {
            case TEXT -> MessageContentType.TEXT;
            case IMAGE -> MessageContentType.IMAGE;
            case SYSTEM -> MessageContentType.SYSTEM;
            case MEMBER_LEFT -> MessageContentType.MEMBER_LEFT;
            case MEMBER_KICKED -> MessageContentType.MEMBER_KICKED;
        };
    }
}
