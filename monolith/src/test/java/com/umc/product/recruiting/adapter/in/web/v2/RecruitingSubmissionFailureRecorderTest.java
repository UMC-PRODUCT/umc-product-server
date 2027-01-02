package com.umc.product.recruiting.adapter.in.web.v2;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.CannotCreateTransactionException;

import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DisplayName("지원서 제출 실패 기록")
class RecruitingSubmissionFailureRecorderTest {

    private static final Instant ARRIVED_AT = Instant.parse("2026-12-15T14:59:58.500Z");
    private static final String METRIC = "recruiting.application.submit.failures";

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final RecruitingSubmissionFailureRecorder recorder = new RecruitingSubmissionFailureRecorder(meterRegistry);
    private final Logger logger = (Logger) LoggerFactory.getLogger(RecruitingSubmissionFailureRecorder.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void attachAppender() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        logger.detachAppender(appender);
    }

    @Test
    @DisplayName("연결을 얻지 못한 실패는 회원·공고·도착 시각·오류 이름만 남기고 센다")
    void recordsServerFaultWithoutDetails() {
        RuntimeException failure = new CannotCreateTransactionException(
            "Could not open JPA EntityManager for applicant@example.com"
        );

        recorder.recordIfServerFault(7L, 3L, ARRIVED_AT, failure);

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getMessage()).isEqualTo("recruiting_application_submit_failed");
            assertThat(List.of(event.getArgumentArray()).stream().map(Object::toString).toList()).containsExactly(
                "memberId=7",
                "noticeId=3",
                "arrivedAt=" + ARRIVED_AT,
                "errorCode=CannotCreateTransactionException"
            );
            assertThat(event.getFormattedMessage()).doesNotContain("applicant@example.com");
        });
        assertThat(meterRegistry.get(METRIC).tag("code", "CannotCreateTransactionException").counter().count())
            .isEqualTo(1);
    }

    @Test
    @DisplayName("락 대기 초과는 서버 탓으로 센다")
    void recordsLockTimeout() {
        recorder.recordIfServerFault(
            7L,
            3L,
            ARRIVED_AT,
            new RecruitingDomainException(RecruitingErrorCode.RECRUITING_CONCURRENCY_LOCK_TIMEOUT)
        );

        assertThat(meterRegistry.get(METRIC).tag("code", "RECRUITING-0322").counter().count()).isEqualTo(1);
    }

    @Test
    @DisplayName("마감·이미 지원·처리 중 같은 지원자 쪽 거절은 남기지 않는다")
    void ignoresApplicantSideRejections() {
        List.of(
            RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED,
            RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS,
            RecruitingErrorCode.RECRUITING_APPLICATION_SUBMISSION_IN_PROGRESS
        ).forEach(code -> recorder.recordIfServerFault(7L, 3L, ARRIVED_AT, new RecruitingDomainException(code)));

        assertThat(appender.list).isEmpty();
        assertThat(meterRegistry.find(METRIC).counters()).isEmpty();
    }
}
