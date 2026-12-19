package com.umc.product.recruiting.adapter.in.web.v2;

import static net.logstash.logback.argument.StructuredArguments.kv;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.umc.product.global.exception.BusinessException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 서버 탓으로 끝난 지원서 제출을 남긴다. 5xx와 락 대기 초과만 세고, 지원자 입력 오류와 연타 거절은 세지 않는다.
 * 마감 뒤 누락을 찾을 때 이 기록으로 회원을 찾는다. 답변·이메일·예외 메시지는 남기지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class RecruitingSubmissionFailureRecorder {

    private static final String FAILURE_METRIC = "recruiting.application.submit.failures";

    private final MeterRegistry meterRegistry;

    /**
     * 기록하다 실패해도 원래 예외를 가리지 않도록 여기서 삼킨다.
     */
    void recordIfServerFault(Long memberId, Long noticeId, Instant arrivedAt, RuntimeException exception) {
        if (!isServerFault(exception)) {
            return;
        }
        try {
            String errorCode = codeOf(exception);
            log.warn(
                "recruiting_application_submit_failed",
                kv("memberId", memberId),
                kv("noticeId", noticeId),
                kv("arrivedAt", arrivedAt),
                kv("errorCode", errorCode)
            );
            Counter.builder(FAILURE_METRIC)
                .tag("code", errorCode)
                .register(meterRegistry)
                .increment();
        } catch (RuntimeException recordingFailure) {
            log.debug("recruiting_application_submit_failure_not_recorded", recordingFailure);
        }
    }

    private static boolean isServerFault(RuntimeException exception) {
        if (!(exception instanceof BusinessException businessException)) {
            return true;
        }
        return businessException.getBaseCode() == RecruitingErrorCode.RECRUITING_CONCURRENCY_LOCK_TIMEOUT
            || businessException.getBaseCode().getHttpStatus().is5xxServerError();
    }

    private static String codeOf(RuntimeException exception) {
        return exception instanceof BusinessException businessException
            ? businessException.getBaseCode().getCode()
            : exceptionName(exception.getClass());
    }

    private static String exceptionName(Class<?> type) {
        return type.getSimpleName().isEmpty() ? type.getName() : type.getSimpleName();
    }
}
