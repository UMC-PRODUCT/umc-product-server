package com.umc.product.community.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.umc.product.community.application.port.out.thread.dto.CommunityThreadListCondition;
import com.umc.product.community.application.port.out.thread.dto.CommunityThreadListRows;
import com.umc.product.community.application.port.out.thread.dto.CommunityThreadMemberRow;
import com.umc.product.community.application.port.out.thread.dto.JoinedThreadLastMessageRow;
import com.umc.product.community.domain.CommunityThread;
import com.umc.product.community.domain.CommunityThreadMember;
import com.umc.product.community.domain.enums.CommunityThreadCategory;
import com.umc.product.community.domain.enums.CommunityThreadMemberState;
import com.umc.product.support.PersistenceAdapterTest;

import jakarta.persistence.EntityManagerFactory;

@PersistenceAdapterTest
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(CommunityThreadQueryRepository.class)
@DisplayName("CommunityThreadQueryRepository 읽기 모델")
class CommunityThreadReadQueryRepositoryTest {

    private static final Long REQUESTER_ID = 100L;
    private static final Instant NOW = Instant.parse("2026-07-18T00:00:00Z");

    @Autowired
    CommunityThreadQueryRepository sut;

    @Autowired
    CommunityThreadRepository threadRepository;

    @Autowired
    CommunityThreadMemberRepository memberRepository;

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    Statistics statistics;

    @BeforeEach
    void setUpStatistics() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    @DisplayName("고정글 전체와 일반글 offset 페이지를 활동시각/ID 역순으로 분리하고 일반 total을 세 쿼리로 계산한다")
    void searchThreads_고정_일반_분리와_total을_고정_쿼리로_조회한다() {
        // given
        CommunityThread pinnedFirst = persistThread(1_001L, "고정 1", CommunityThreadCategory.STUDY);
        CommunityThread pinnedSecond = persistThread(1_002L, "고정 2", CommunityThreadCategory.STUDY);
        CommunityThread unpinnedFirst = persistThread(1_003L, "일반 1", CommunityThreadCategory.STUDY);
        CommunityThread unpinnedSecond = persistThread(1_004L, "일반 2", CommunityThreadCategory.STUDY);
        CommunityThread unpinnedThird = persistThread(1_005L, "일반 3", CommunityThreadCategory.STUDY);
        persistRequesterMembership(pinnedFirst, true);
        persistRequesterMembership(pinnedSecond, true);
        persistRequesterMembership(unpinnedFirst, false);
        persistRequesterMembership(unpinnedSecond, false);
        persistRequesterMembership(unpinnedThird, false);
        persistMembership(pinnedSecond, 200L);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.searchThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, null, 1, 1
        ));

        // then
        assertThat(result.pinned()).extracting(row -> row.threadId())
            .containsExactly(pinnedSecond.getId(), pinnedFirst.getId());
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(unpinnedSecond.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(3L);
        assertThat(result.pinned().get(0).memberCount()).isEqualTo(2L);
        Set<Long> pinnedIds = new HashSet<>(result.pinned().stream().map(row -> row.threadId()).toList());
        assertThat(result.unpinned()).noneMatch(row -> pinnedIds.contains(row.threadId()));
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("카테고리/키워드/스레드 ID 필터와 ACTIVE 멤버십 및 비삭제 조건을 모두 적용한다")
    void searchThreads_필터와_접근_조건을_함께_적용한다() {
        // given
        CommunityThread visible = persistThread(1_011L, "Spring 질문", CommunityThreadCategory.QNA);
        CommunityThread read = persistThread(1_012L, "Spring 답변", CommunityThreadCategory.QNA);
        CommunityThread otherCategory = persistThread(1_013L, "Spring 스터디", CommunityThreadCategory.STUDY);
        CommunityThread deleted = persistThread(1_014L, "Spring 삭제", CommunityThreadCategory.QNA);
        CommunityThread outsider = persistThread(1_015L, "Spring 외부", CommunityThreadCategory.QNA);
        CommunityThread left = persistThread(1_016L, "Spring 탈퇴", CommunityThreadCategory.QNA);
        deleted.delete(NOW.plusSeconds(1));
        persistRequesterMembership(visible, false);
        persistRequesterMembership(read, false);
        persistRequesterMembership(otherCategory, false);
        persistRequesterMembership(deleted, false);
        persistMembership(outsider, 999L);
        CommunityThreadMember leftMembership = persistRequesterMembership(left, false);
        leftMembership.leave(NOW.plusSeconds(1));
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.searchThreads(new CommunityThreadListCondition(
            REQUESTER_ID,
            CommunityThreadCategory.QNA,
            Set.of(visible.getId(), otherCategory.getId(), deleted.getId(), outsider.getId(), left.getId()),
            "spring",
            0,
            20
        ));

        // then
        assertThat(result.pinned()).isEmpty();
        assertThat(result.unpinned()).extracting(row -> row.threadId()).containsExactly(visible.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(1L);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("멤버 읽기 projection은 ACTIVE 멤버만 ID 순서로 한 쿼리에 반환한다")
    void listActiveThreadMembers_ACTIVE만_한_쿼리로_조회한다() {
        // given
        CommunityThread thread = persistThread(1_021L, "멤버", CommunityThreadCategory.FREE);
        persistMembership(thread, 30L);
        persistMembership(thread, 10L);
        CommunityThreadMember left = persistMembership(thread, 20L);
        left.leave(NOW.plusSeconds(1));
        flushAndClear();

        // when
        List<CommunityThreadMemberRow> result = sut.listActiveThreadMembers(thread.getId());

        // then
        assertThat(result).extracting(CommunityThreadMemberRow::memberId).containsExactly(10L, 30L);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("browse는 내 핀과 내 일반 스레드만 반환하고 비멤버 스레드는 제외한다")
    void browseThreads_내_스레드만_반환하고_비멤버는_제외한다() {
        // given
        CommunityThread myPinned = persistThread(2_001L, "내 핀", CommunityThreadCategory.STUDY);
        CommunityThread myUnpinned = persistThread(2_002L, "내 일반", CommunityThreadCategory.STUDY);
        CommunityThread foreign = persistThread(2_003L, "남의 스레드", CommunityThreadCategory.STUDY);
        CommunityThread deleted = persistThread(2_004L, "삭제됨", CommunityThreadCategory.STUDY);
        persistRequesterMembership(myPinned, true);
        persistRequesterMembership(myUnpinned, false);
        persistMembership(foreign, 999L);
        persistRequesterMembership(deleted, false);
        deleted.delete(NOW.plusSeconds(1));
        threadRepository.save(deleted);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, null, 0, 20
        ));

        // then
        assertThat(result.pinned()).extracting(row -> row.threadId())
            .containsExactly(myPinned.getId());
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(myUnpinned.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(1L);
        assertThat(result.unpinned())
            .singleElement()
            .satisfies(row -> assertThat(row.requesterState())
                .isEqualTo(CommunityThreadMemberState.ACTIVE));
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("browse는 ACTIVE·강퇴 미확인(KICKED) 스레드만 남기고 탈퇴·강퇴 확인 스레드는 제외한다")
    void browseThreads_ACTIVE와_강퇴_미확인만_남긴다() {
        // given
        CommunityThread open = persistThread(2_401L, "공개 스레드", CommunityThreadCategory.FREE);
        CommunityThread kickedPending = persistThread(2_402L, "강퇴 미확인 스레드", CommunityThreadCategory.FREE);
        CommunityThread left = persistThread(2_403L, "탈퇴한 스레드", CommunityThreadCategory.FREE);
        CommunityThread kickedAcknowledged = persistThread(2_404L, "강퇴 확인된 스레드", CommunityThreadCategory.FREE);
        persistRequesterMembership(open, false);
        persistKickedMembership(kickedPending);
        persistLeftMembership(left);
        persistAcknowledgedKickedMembership(kickedAcknowledged);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, CommunityThreadCategory.FREE, null, null, 0, 20
        ));

        // then
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactlyInAnyOrder(open.getId(), kickedPending.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(2L);
    }

    @Test
    @DisplayName("browse 검색도 강퇴를 확인한 스레드를 제외한다")
    void browseThreads_검색에서도_강퇴를_확인한_스레드를_제외한다() {
        // given
        CommunityThread open = persistThread(2_501L, "스터디 모집", CommunityThreadCategory.PROJECT);
        CommunityThread kickedAcknowledged = persistThread(2_502L, "스터디 마감", CommunityThreadCategory.PROJECT);
        persistRequesterMembership(open, false);
        persistAcknowledgedKickedMembership(kickedAcknowledged);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, "스터디", 0, 20
        ));

        // then
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(open.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(1L);
    }

    @Test
    @DisplayName("browse 스레드 ID 필터는 가입한 해당 스레드만 고정/전체에 남기고 비멤버 스레드는 제외한다")
    void browseThreads_스레드_ID_필터를_적용한다() {
        // given
        CommunityThread joinedUnread = persistThread(2_101L, "안읽음 일반", CommunityThreadCategory.QNA);
        CommunityThread joinedRead = persistThread(2_102L, "읽음 일반", CommunityThreadCategory.QNA);
        CommunityThread foreign = persistThread(2_103L, "남의 스레드", CommunityThreadCategory.QNA);
        CommunityThread pinnedUnread = persistThread(2_104L, "안읽음 핀", CommunityThreadCategory.QNA);
        CommunityThread pinnedRead = persistThread(2_105L, "읽음 핀", CommunityThreadCategory.QNA);
        persistRequesterMembership(joinedUnread, false);
        persistRequesterMembership(joinedRead, false);
        persistMembership(foreign, 999L);
        persistRequesterMembership(pinnedUnread, true);
        persistRequesterMembership(pinnedRead, true);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null,
            Set.of(joinedUnread.getId(), pinnedUnread.getId(), foreign.getId()), null, 0, 20
        ));

        // then
        assertThat(result.pinned()).extracting(row -> row.threadId())
            .containsExactly(pinnedUnread.getId());
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(joinedUnread.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(1L);
    }

    @Test
    @DisplayName("참여 중이고 메시지가 있는 스레드의 마지막 메시지 위치만 반환한다")
    void listJoinedThreadLastMessages_참여_중이고_메시지가_있는_스레드만_반환한다() {
        // given
        CommunityThread joined = persistThread(2_301L, "참여 중", CommunityThreadCategory.QNA);
        CommunityThread empty = persistThread(2_302L, "메시지 없음", CommunityThreadCategory.QNA);
        CommunityThread left = persistThread(2_303L, "탈퇴", CommunityThreadCategory.QNA);
        CommunityThread deleted = persistThread(2_304L, "삭제", CommunityThreadCategory.QNA);
        joined.updateLastMessage(11L, "메시지", REQUESTER_ID, NOW);
        left.updateLastMessage(12L, "메시지", REQUESTER_ID, NOW);
        deleted.updateLastMessage(13L, "메시지", REQUESTER_ID, NOW);
        deleted.delete(NOW.plusSeconds(1));
        persistRequesterMembership(joined, false);
        persistRequesterMembership(empty, false);
        persistLeftMembership(left);
        persistRequesterMembership(deleted, false);
        flushAndClear();

        // when
        List<JoinedThreadLastMessageRow> result = sut.listJoinedThreadLastMessages(REQUESTER_ID);

        // then
        assertThat(result).containsExactly(new JoinedThreadLastMessageRow(joined.getId(), 2_301L, 11L));
    }

    @Test
    @DisplayName("browse 검색은 고정/전체 분리 없이 매칭 스레드를 한 목록에 담고 고정을 상단에 두며 제목·소개글을 함께 본다")
    void browseThreads_검색은_단일_목록으로_고정을_상단에_둔다() {
        // given
        CommunityThread pinnedMatch = persistThread(2_201L, "축구 모임", CommunityThreadCategory.FREE);
        CommunityThread joinedMatch = persistThread(2_202L, "축구 번개", CommunityThreadCategory.FREE);
        CommunityThread descriptionMatch = persistThread(
            2_203L, "주말 운동", "축구 하실 분 모집합니다", CommunityThreadCategory.FREE
        );
        CommunityThread noMatch = persistThread(2_204L, "야구 모임", CommunityThreadCategory.FREE);
        persistRequesterMembership(pinnedMatch, true);
        persistRequesterMembership(joinedMatch, false);
        persistRequesterMembership(descriptionMatch, false);
        persistRequesterMembership(noMatch, false);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, "축구", 0, 20
        ));

        // then
        assertThat(result.pinned()).isEmpty();
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(pinnedMatch.getId(), descriptionMatch.getId(), joinedMatch.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(3L);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2L);
    }

    @Test
    @DisplayName("browse 검색 결과가 고정 스레드뿐이어도 total이 고정 스레드를 센다")
    void browseThreads_검색_total은_고정_스레드를_포함한다() {
        // given
        CommunityThread pinnedMatch = persistThread(2_211L, "축구 모임", CommunityThreadCategory.FREE);
        CommunityThread noMatch = persistThread(2_212L, "야구 모임", CommunityThreadCategory.FREE);
        persistRequesterMembership(pinnedMatch, true);
        persistRequesterMembership(noMatch, false);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, "축구", 0, 20
        ));

        // then
        assertThat(result.pinned()).isEmpty();
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(pinnedMatch.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(1L);
    }

    @Test
    @DisplayName("browse 검색 페이징은 고정 스레드를 포함한 단일 목록 기준으로 offset을 센다")
    void browseThreads_검색_페이징은_고정을_포함해_계산한다() {
        // given
        CommunityThread pinnedMatch = persistThread(2_221L, "축구 모임", CommunityThreadCategory.FREE);
        CommunityThread olderMatch = persistThread(2_222L, "축구 번개", CommunityThreadCategory.FREE);
        CommunityThread newerMatch = persistThread(2_223L, "축구 리그", CommunityThreadCategory.FREE);
        persistRequesterMembership(pinnedMatch, true);
        persistRequesterMembership(olderMatch, false);
        persistRequesterMembership(newerMatch, false);
        flushAndClear();

        // when
        CommunityThreadListRows result = sut.browseThreads(new CommunityThreadListCondition(
            REQUESTER_ID, null, null, "축구", 1, 1
        ));

        // then
        assertThat(result.unpinned()).extracting(row -> row.threadId())
            .containsExactly(newerMatch.getId());
        assertThat(result.unpinnedTotal()).isEqualTo(3L);
    }

    private CommunityThread persistThread(
        Long chatRoomId,
        String title,
        CommunityThreadCategory category
    ) {
        return persistThread(chatRoomId, title, null, category);
    }

    private CommunityThread persistThread(
        Long chatRoomId,
        String title,
        String description,
        CommunityThreadCategory category
    ) {
        return threadRepository.save(CommunityThread.create(
            chatRoomId,
            title,
            description,
            category,
            "💬",
            REQUESTER_ID,
            NOW
        ));
    }

    private CommunityThreadMember persistRequesterMembership(
        CommunityThread thread,
        boolean pinned
    ) {
        CommunityThreadMember member = CommunityThreadMember.createOwner(thread.getId(), REQUESTER_ID, NOW);
        if (pinned) {
            member.pin();
        }
        return memberRepository.save(member);
    }

    private CommunityThreadMember persistMembership(CommunityThread thread, Long memberId) {
        return memberRepository.save(CommunityThreadMember.createMember(thread.getId(), memberId, NOW));
    }

    private CommunityThreadMember persistKickedMembership(CommunityThread thread) {
        CommunityThreadMember member = CommunityThreadMember.createMember(thread.getId(), REQUESTER_ID, NOW);
        member.kick(NOW.plusSeconds(1));
        return memberRepository.save(member);
    }

    private CommunityThreadMember persistAcknowledgedKickedMembership(CommunityThread thread) {
        CommunityThreadMember member = CommunityThreadMember.createMember(thread.getId(), REQUESTER_ID, NOW);
        member.kick(NOW.plusSeconds(1));
        member.acknowledgeKick();
        return memberRepository.save(member);
    }

    private CommunityThreadMember persistLeftMembership(CommunityThread thread) {
        CommunityThreadMember member = CommunityThreadMember.createMember(thread.getId(), REQUESTER_ID, NOW);
        member.leave(NOW.plusSeconds(1));
        return memberRepository.save(member);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
        statistics.clear();
    }
}
