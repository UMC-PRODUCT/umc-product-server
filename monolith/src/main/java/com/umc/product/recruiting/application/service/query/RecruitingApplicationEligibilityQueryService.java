package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationEligibilityUseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationEligibilityInfo;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingApplicationEligibilityQueryService implements GetRecruitingApplicationEligibilityUseCase {

    /**
     * 화면은 접수 종료 시각에 버튼을 닫는다. 유예는 그 전에 누른 제출이 늦게 도착할 때만 쓴다.
     */
    private static final Duration NO_CLOSING_GRACE = Duration.ZERO;

    private final RecruitingApplicationEligibilityEvaluator eligibilityEvaluator;
    private final Clock clock;

    @Override
    public RecruitingApplicationEligibilityInfo getEligibility(Long memberId, Long noticeId) {
        Instant now = Instant.now(clock);
        RecruitingApplicant applicant = eligibilityEvaluator.getApplicant(memberId);
        RecruitingApplicationForm target = eligibilityEvaluator.getTarget(noticeId, now);
        return RecruitingApplicationEligibilityInfo.from(eligibilityEvaluator.evaluate(
            target,
            applicant,
            now,
            NO_CLOSING_GRACE
        ));
    }
}
