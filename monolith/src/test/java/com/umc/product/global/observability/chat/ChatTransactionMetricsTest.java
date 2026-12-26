package com.umc.product.global.observability.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionExecution;

import com.p6spy.engine.spy.P6DataSource;
import com.umc.product.community.application.service.message.CommunityThreadMessageCommandService;

import io.micrometer.core.instrument.MockClock;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class ChatTransactionMetricsTest {

    private static final String SELECT_FOR_UPDATE =
        "select t.id from community_thread t where t.id=? for no key update of t";
    private static final String UPDATE_THREAD =
        "update community_thread set last_message_id=? where id=? and last_message_id<?";
    private static final String UPDATE_MEMBER = "update community_thread_member set unread_count=? where id=?";
    private static final String INSERT_MESSAGE =
        "insert into chat_message (room_id) values (?) on conflict do nothing returning id";

    private final MockClock clock = new MockClock();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry(SimpleConfig.DEFAULT, clock);
    private final ChatTransactionMetrics metrics = new ChatTransactionMetrics(registry);

    @Mock
    private TransactionExecution transaction;

    @BeforeEach
    void setUp() {
        given(transaction.getTransactionName())
            .willReturn(CommunityThreadMessageCommandService.class.getName() + ".create");
    }

    @Test
    @DisplayName("SELECT FOR UPDATE로 락을 잡으면 그 뒤부터 커밋까지를 락 보유 시간으로 기록한다")
    void recordsHoldTimeAfterSelectForUpdate() {
        // given
        metrics.beforeBegin(transaction);
        clock.add(30, TimeUnit.MILLISECONDS);
        metrics.recordSql(SELECT_FOR_UPDATE, TimeUnit.MILLISECONDS.toNanos(30), null, false, 0);

        // when
        clock.add(20, TimeUnit.MILLISECONDS);
        commit();

        // then
        assertThat(phase("after_first_lock").totalTime(TimeUnit.MILLISECONDS)).isEqualTo(20);
        assertThat(phase("total").totalTime(TimeUnit.MILLISECONDS)).isEqualTo(50);
        assertThat(registry.get("umc.chat.sql")
            .tags("table", "community_thread", "statement", "select_for_update", "outcome", "success")
            .timer().totalTime(TimeUnit.MILLISECONDS)).isEqualTo(30);
    }

    @Test
    @DisplayName("SELECT FOR UPDATE가 없어도 스레드 행 UPDATE부터 커밋까지를 락 보유 시간으로 기록한다")
    void recordsHoldTimeAfterThreadUpdate() {
        // given
        metrics.beforeBegin(transaction);
        metrics.recordSql(INSERT_MESSAGE, 1, null, false, 1);
        clock.add(10, TimeUnit.MILLISECONDS);
        metrics.recordSql(UPDATE_THREAD, 1, null, false, 1);

        // when
        clock.add(5, TimeUnit.MILLISECONDS);
        commit();

        // then
        assertThat(phase("after_first_lock").totalTime(TimeUnit.MILLISECONDS)).isEqualTo(5);
    }

    @Test
    @DisplayName("갱신된 행이 없는 스레드 UPDATE와 멤버 행 UPDATE는 스레드 락으로 세지 않는다")
    void ignoresUpdatesWithoutParentRowLock() {
        // given
        metrics.beforeBegin(transaction);

        // when
        metrics.recordSql(UPDATE_THREAD, 1, null, false, 0);
        metrics.recordSql(UPDATE_MEMBER, 1, null, true, 3);
        commit();

        // then
        assertThat(registry.find("umc.chat.transaction").tag("phase", "after_first_lock").timer()).isNull();
        assertThat(registry.get("umc.chat.jdbc.calls").summary().totalAmount()).isEqualTo(2);
    }

    @Test
    @DisplayName("데드락으로 실패한 SQL은 deadlock 결과로 기록하고 락을 잡은 것으로 세지 않는다")
    void recordsDeadlock() {
        // given
        metrics.beforeBegin(transaction);

        // when
        metrics.recordSql(UPDATE_THREAD, 1, new SQLException("deadlock detected", "40P01"), false, 0);
        metrics.afterRollback(transaction, null);

        // then
        assertThat(registry.get("umc.chat.sql").tag("outcome", "deadlock").timer().count()).isEqualTo(1);
        assertThat(registry.find("umc.chat.transaction").tag("phase", "after_first_lock").timer()).isNull();
    }

    @Test
    @DisplayName("JDBC로 실행한 단건과 배치 UPDATE의 갱신 건수로 락 보유 여부를 판단한다")
    void readsUpdatedRowsFromJdbcEvents(
        @Mock DataSource delegate, @Mock Connection connection, @Mock PreparedStatement statement
    ) throws Exception {
        // given
        given(delegate.getConnection()).willReturn(connection);
        given(connection.prepareStatement(anyString())).willReturn(statement);
        given(statement.executeUpdate()).willReturn(0);
        given(statement.executeBatch()).willReturn(new int[]{1});
        P6DataSource dataSource = new P6DataSource(delegate);
        ChatMetricsJdbcEventListener listener = new ChatMetricsJdbcEventListener(metrics);
        dataSource.setJdbcEventListenerFactory(() -> listener);
        metrics.beforeBegin(transaction);

        // when
        try (Connection spied = dataSource.getConnection();
            PreparedStatement update = spied.prepareStatement(UPDATE_THREAD)) {
            update.executeUpdate();
            clock.add(10, TimeUnit.MILLISECONDS);
            update.addBatch();
            update.executeBatch();
            clock.add(5, TimeUnit.MILLISECONDS);
            spied.commit();
        }
        clock.add(100, TimeUnit.MILLISECONDS);
        metrics.afterCommit(transaction, null);

        // then
        assertThat(phase("after_first_lock").totalTime(TimeUnit.MILLISECONDS)).isEqualTo(5);
    }

    private void commit() {
        metrics.beforeJdbcCommit();
        metrics.afterJdbcCompletion(null);
        metrics.afterCommit(transaction, null);
    }

    private Timer phase(String phase) {
        return registry.get("umc.chat.transaction").tags("operation", "message_create", "phase", phase).timer();
    }
}
