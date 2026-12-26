package com.umc.product.community.application.service.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.umc.product.community.application.port.in.command.thread.KickCommunityThreadMemberUseCase;
import com.umc.product.community.application.port.in.command.thread.dto.KickCommunityThreadMemberCommand;
import com.umc.product.community.application.port.in.command.thread.dto.ThreadActorCommand;
import com.umc.product.community.application.port.in.query.thread.message.dto.CommunityThreadMessageMutationInfo;
import com.umc.product.community.application.port.out.thread.LoadCommunityThreadPort;
import com.umc.product.community.domain.CommunityThread;
import com.umc.product.community.domain.exception.CommunityDomainException;
import com.umc.product.support.concurrency.PostgreSqlTransactionRace.TransactionCall;

@DisplayName("명시적 배타 락이 없는 발송의 실제 트랜잭션 동시성")
@TestPropertySource(properties = "app.event-outbox.relay-enabled=false")
class CommunityThreadLockFreeSendConcurrencyIntegrationTest
    extends CommunityThreadConcurrencyIntegrationSupport {

    private static final int ROUNDS = 15;
    private static final Instant MESSAGE_AT = Instant.parse("2026-07-18T01:00:00Z");

    @Autowired
    KickCommunityThreadMemberUseCase kickUseCase;
    @Autowired
    LoadCommunityThreadPort loadThreadPort;

    @Test
    @DisplayName("발송과 퇴장, 강퇴가 겹쳐도 데드락 없이 성공하거나 권한 오류로만 끝난다")
    void send_퇴장과_강퇴와_겹쳐도_데드락이_없다() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            // given
            ThreadContext thread = createThread();
            boolean kick = round % 2 == 0;
            CountDownLatch start = new CountDownLatch(1);
            TransactionCall<CommunityThreadMessageMutationInfo> send = race.submit(() -> {
                race.await(start, "발송 시작");
                return createThreadMessageUseCase.create(communityText(thread, MEMBER_ID, UUID.randomUUID()));
            });
            TransactionCall<Object> exit = race.submit(() -> {
                race.await(start, "퇴장 시작");
                return kick
                    ? kickUseCase.kick(new KickCommunityThreadMemberCommand(thread.threadId(), OWNER_ID, MEMBER_ID))
                    : leaveThreadUseCase.leave(new ThreadActorCommand(thread.threadId(), MEMBER_ID));
            });

            // when
            start.countDown();

            // then
            exit.future().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            try {
                send.future().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (ExecutionException failure) {
                assertThat(failure.getCause()).isInstanceOf(CommunityDomainException.class);
            }
            assertThat(loadChatMemberPort.existsByRoomIdAndMemberId(thread.roomId(), MEMBER_ID)).isFalse();
        }
    }

    @Test
    @DisplayName("발송이 스레드 행을 갱신한 뒤 시작한 퇴장은 발송 커밋을 기다렸다가 둘 다 성공한다")
    void leave_발송_커밋을_기다린다() throws Exception {
        // given
        ThreadContext thread = createThread();
        CountDownLatch sent = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        TransactionCall<CommunityThreadMessageMutationInfo> send = race.submit(() -> {
            CommunityThreadMessageMutationInfo result = createThreadMessageUseCase.create(
                communityText(thread, MEMBER_ID, UUID.randomUUID()));
            sent.countDown();
            race.await(release, "발송 커밋 허용");
            return result;
        });
        race.await(sent, "발송 저장");

        // when
        TransactionCall<Object> leave = race.submit(() ->
            leaveThreadUseCase.leave(new ThreadActorCommand(thread.threadId(), MEMBER_ID)));
        try {
            race.awaitPostgreSqlLockWait(leave);
        } finally {
            release.countDown();
        }

        // then
        Long messageId = send.future().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).message().messageId();
        leave.future().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(loadThreadPort.findById(thread.threadId()).orElseThrow().getLastMessageId()).isEqualTo(messageId);
        assertThat(loadChatMemberPort.existsByRoomIdAndMemberId(thread.roomId(), MEMBER_ID)).isFalse();
    }

    @Test
    @DisplayName("두 회원이 동시에 여러 번 보내도 마지막 메시지는 가장 큰 ID로 남는다")
    void send_동시에_보내도_마지막_메시지는_가장_큰_ID다() throws Exception {
        // given
        ThreadContext thread = createThread();
        CountDownLatch start = new CountDownLatch(1);
        List<TransactionCall<CommunityThreadMessageMutationInfo>> calls = new ArrayList<>();
        for (Long sender : List.of(OWNER_ID, MEMBER_ID)) {
            calls.add(race.submit(() -> {
                race.await(start, "동시 발송 시작");
                return createThreadMessageUseCase.create(communityText(thread, sender, UUID.randomUUID()));
            }));
        }

        // when
        start.countDown();
        long greatest = 0L;
        for (TransactionCall<CommunityThreadMessageMutationInfo> call : calls) {
            greatest = Math.max(greatest, call.future().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).message().messageId());
        }

        // then
        assertThat(loadThreadPort.findById(thread.threadId()).orElseThrow().getLastMessageId()).isEqualTo(greatest);
    }

    @Test
    @DisplayName("조건부 갱신은 더 작은 ID와 삭제된 스레드를 무시하고 제목은 건드리지 않는다")
    void updateLastMessageIfNewer_더_작은_ID와_삭제된_스레드를_무시한다() {
        // given
        ThreadContext thread = createThread();

        // when & then
        assertThat(update(thread, 100L)).isTrue();
        assertThat(update(thread, 99L)).isFalse();
        CommunityThread updated = loadThreadPort.findById(thread.threadId()).orElseThrow();
        assertThat(updated.getLastMessageId()).isEqualTo(100L);
        assertThat(updated.getTitle()).isEqualTo("동시성 스레드");

        updated.delete(MESSAGE_AT);
        saveThreadPort.save(updated);
        assertThat(update(thread, 101L)).isFalse();
        assertThatThrownBy(() -> createThreadMessageUseCase.create(communityText(thread, OWNER_ID, UUID.randomUUID())))
            .isInstanceOf(CommunityDomainException.class);
    }

    private boolean update(ThreadContext thread, Long messageId) {
        return Boolean.TRUE.equals(new TransactionTemplate(transactionManager)
            .execute(status -> saveThreadPort.updateLastMessageIfNewer(
                thread.threadId(), messageId, "미리보기", OWNER_ID, MESSAGE_AT)));
    }
}
