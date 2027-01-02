package com.umc.product.recruiting.application.service.query;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplicant;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.RecruitingApplicationEligibility;
import com.umc.product.recruiting.domain.RecruitingApplicationEligibilityPolicy;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;

import lombok.RequiredArgsConstructor;

/**
 * 지원 가능 여부 판단 재료를 모은다: 회원 → 지원자, 공고 ID → 탭에 보이는 공고, 같은 기수 지원서 → 정책.
 * 지원 가능 여부 조회, 포트폴리오 업로드 준비, 지원서 제출이 같은 순서로 부른다. 제출은 getTarget과 evaluate 사이에 지원자 락을 잡는다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingApplicationEligibilityEvaluator {

    private final GetMemberUseCase getMemberUseCase;
    private final RecruitingNoticeV2Finder noticeFinder;
    private final LoadRecruitingApplicationPort loadApplicationPort;

    /**
     * 학교가 있는 회원만 지원자가 된다. 지원서 이름·이메일은 회원 이름·계정 이메일이다.
     */
    public RecruitingApplicant getApplicant(Long memberId) {
        MemberInfo member = getMemberUseCase.getById(memberId);
        member.validateHasSchool();
        return RecruitingApplicant.of(member.id(), member.schoolId(), member.name(), member.email());
    }

    /**
     * 탭에 보이는 공고만 판단 대상이다. 학교는 여기서 보지 않고 정책이 사유로 판단한다.
     */
    public RecruitingApplicationForm getTarget(Long noticeId, Instant now) {
        return noticeFinder.getVisibleNotice(noticeId, now);
    }

    /**
     * @param closingGrace 접수 종료 뒤에도 받는 시간. 제출만 넘기고 화면용 조회는 {@link Duration#ZERO}다
     */
    public RecruitingApplicationEligibility evaluate(
        RecruitingApplicationForm target,
        RecruitingApplicant applicant,
        Instant now,
        Duration closingGrace
    ) {
        List<RecruitingApplication> applicationsInGisu = loadApplicationPort.listByGisuIdAndApplicant(
            target.getRound().getSeason().getGisuId(),
            applicant.memberId(),
            applicant.normalizedEmail()
        );
        return RecruitingApplicationEligibilityPolicy.evaluate(
            target,
            applicant,
            applicationsInGisu,
            now,
            closingGrace
        );
    }
}
