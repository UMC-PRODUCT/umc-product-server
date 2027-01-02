package com.umc.product.recruiting.domain;

import java.time.Instant;

/**
 * 공고가 접수 중인지 마감인지. 내 지원서 카드의 공고 칩과 비로그인 공고 목록의 탭 값으로 쓴다.
 * 마감 판정은 공고 탭과 같은 {@link RecruitingRound#isClosedAt}이고, 남은 일수(D-n)는 없다.
 */
public enum RecruitingNoticeStatus {
    OPEN,
    CLOSED;

    public static RecruitingNoticeStatus of(RecruitingRound round, Instant currentTime) {
        return round.isClosedAt(currentTime) ? CLOSED : OPEN;
    }
}
