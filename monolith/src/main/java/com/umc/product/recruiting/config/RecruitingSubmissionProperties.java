package com.umc.product.recruiting.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 지원서 제출 설정. 기본값(유예 30초, 락 대기 10초)은 {@code application.yml}에만 둔다.
 *
 * @param closingGrace         접수 종료 시각 뒤에도 제출을 받는 시간. 화면 버튼은 종료 시각에 닫히고, 그 전에 누른 요청이 늦게 도착해도 받으려는 값이다
 * @param applicantLockTimeout 같은 기수·회원 락을 기다리는 시간. 운영진 작업과 겹쳐도 거절하지 않고 기다린다.
 *                             회원 키와 이메일 키를 차례로 잡으므로 키마다 이 시간까지 기다린다
 */
@ConfigurationProperties(prefix = "app.recruiting.submission")
public record RecruitingSubmissionProperties(
    Duration closingGrace,
    Duration applicantLockTimeout
) {

    /**
     * 유예는 늦게 도착한 요청을 받으려는 값이라 몇 분이면 충분하다. 더 길면 사실상 마감 연장이다.
     */
    private static final Duration MAX_CLOSING_GRACE = Duration.ofMinutes(10);

    /**
     * lock_timeout 0은 PostgreSQL에서 무제한 대기라 막는다. 상한은 DB 연결을 오래 쥐지 않게 하려는 값이다.
     */
    private static final Duration MAX_LOCK_TIMEOUT = Duration.ofSeconds(30);

    public RecruitingSubmissionProperties {
        requireBetween("closing-grace", closingGrace, Duration.ZERO, MAX_CLOSING_GRACE);
        requireBetween("applicant-lock-timeout", applicantLockTimeout, Duration.ofMillis(1), MAX_LOCK_TIMEOUT);
    }

    private static void requireBetween(String name, Duration value, Duration min, Duration max) {
        if (value == null || value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw new IllegalArgumentException(
                "app.recruiting.submission.%s은 %s 이상 %s 이하여야 해요: %s".formatted(name, min, max, value)
            );
        }
    }
}
