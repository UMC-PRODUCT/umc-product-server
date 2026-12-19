package com.umc.product.recruiting.application.port.out;

import java.time.Duration;
import java.util.Collection;

public interface LockRecruitingApplicantPort {

    /**
     * 기수 단위로 지원자 slot에 advisory lock을 건다. 3초까지 기다리고, 넘기면 {@code RECRUITING-0322}다.
     * 대기 시간은 {@code SET LOCAL lock_timeout}이라 트랜잭션이 끝날 때까지 다른 락 대기에도 그대로 적용된다.
     *
     * @param gisuId 필수
     * @param applicantMemberId 지원자 회원 ID
     * @param normalizedEmails 잠글 이메일 목록. memberId가 {@code null}이면 최소 1건 필요.
     */
    void lockByGisuAndApplicant(Long gisuId, Long applicantMemberId, Collection<String> normalizedEmails);

    /**
     * {@link #lockByGisuAndApplicant(Long, Long, Collection)}와 같고, 락을 {@code timeout}까지 기다린다.
     * 지원서 제출만 쓴다(운영진 작업과 겹쳐도 거절하지 않으려고 더 오래 기다린다).
     */
    void lockByGisuAndApplicant(
        Long gisuId,
        Long applicantMemberId,
        Collection<String> normalizedEmails,
        Duration timeout
    );

    /**
     * 같은 회차·회원의 제출 락을 기다리지 않고 잡는다. 이미 다른 트랜잭션이 쥐고 있으면 {@code false}다.
     * 락은 트랜잭션이 끝나면 풀린다.
     */
    boolean tryLockSubmission(Long roundId, Long applicantMemberId);
}
