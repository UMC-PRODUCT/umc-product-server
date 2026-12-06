package com.umc.product.recruiting.domain;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.umc.product.recruiting.domain.enums.RecruitingApplicationState;
import com.umc.product.recruiting.domain.enums.RecruitingIneligibleReason;

/**
 * 공고 하나에 지금 지원할 수 있는지 판단한다. 사유를 판정 순서대로 모두 모으고, 이어서 제출할 본인 작성 중 지원서를 찾는다.
 * <p>
 * 접수 기간은 회차가, 막는 상태와 발표 전 숨김은 지원서가 판단한다. 같은 사람의 지원서인지는 조회 쿼리가 이미 걸러서 넘긴다.
 * 이어서 제출할 본인 작성 중 지원서는 어느 사유에도 세지 않는다.
 * 이 공고(같은 회차)의 지원서는 {@code ALREADY_APPLIED}로만 세고,
 * 같은 기수 사유({@code ACTIVE_IN_OTHER_SCHOOL}·{@code ACTIVE_IN_GISU})에서는 뺀다.
 */
public final class RecruitingApplicationEligibilityPolicy {

    private RecruitingApplicationEligibilityPolicy() {
    }

    /**
     * @param notice             지원하려는 공고(회차)의 지원 양식
     * @param applicant          지원하는 회원
     * @param applicationsInGisu 같은 기수에 있는 이 회원의 지원서 전부(상태 무관)
     * @param currentTime        요청 시각
     */
    public static RecruitingApplicationEligibility evaluate(
        RecruitingApplicationForm notice,
        RecruitingApplicant applicant,
        List<RecruitingApplication> applicationsInGisu,
        Instant currentTime
    ) {
        RecruitingRound round = notice.getRound();
        Optional<RecruitingApplication> resumableDraft = applicationsInGisu.stream()
            .filter(application -> isOfRound(application, round))
            .filter(application -> application.isMemberDraftOf(applicant.memberId()))
            .findFirst();
        List<RecruitingApplication> others = applicationsInGisu.stream()
            .filter(application -> resumableDraft.map(draft -> draft != application).orElse(true))
            .toList();
        List<RecruitingApplication> sameRound = others.stream()
            .filter(application -> isOfRound(application, round))
            .toList();
        List<RecruitingApplication> blocking = others.stream()
            .filter(application -> !isOfRound(application, round))
            .filter(application -> application.blocksReapplicationAt(currentTime))
            .toList();

        Set<RecruitingIneligibleReason> reasons = EnumSet.noneOf(RecruitingIneligibleReason.class);
        if (!Objects.equals(schoolIdOf(round), applicant.schoolId())) {
            reasons.add(RecruitingIneligibleReason.NOT_MY_SCHOOL);
        }
        if (!round.isLocalApplicationPeriodOpenAt(currentTime, notice.getStatus())) {
            reasons.add(RecruitingIneligibleReason.APPLICATION_CLOSED);
        }
        if (!sameRound.isEmpty()) {
            reasons.add(RecruitingIneligibleReason.ALREADY_APPLIED);
        }
        if (blocking.stream().anyMatch(application -> !isOfSchool(application, schoolIdOf(round)))) {
            reasons.add(RecruitingIneligibleReason.ACTIVE_IN_OTHER_SCHOOL);
        }
        if (!blocking.isEmpty()) {
            reasons.add(RecruitingIneligibleReason.ACTIVE_IN_GISU);
        }

        Optional<RecruitingApplication> submitted = sameRound.stream()
            .filter(application -> RecruitingApplicationState.from(application.getStatus())
                == RecruitingApplicationState.SUBMITTED)
            .findFirst();
        return new RecruitingApplicationEligibility(
            submitted.isPresent() ? RecruitingApplicationState.SUBMITTED : RecruitingApplicationState.NONE,
            submitted.map(RecruitingApplication::getId).orElse(null),
            List.copyOf(reasons),
            resumableDraft.map(RecruitingApplication::getId).orElse(null)
        );
    }

    private static boolean isOfRound(RecruitingApplication application, RecruitingRound round) {
        return application.getRound().getId().equals(round.getId());
    }

    private static boolean isOfSchool(RecruitingApplication application, Long schoolId) {
        return schoolIdOf(application.getRound()).equals(schoolId);
    }

    private static Long schoolIdOf(RecruitingRound round) {
        return round.getSeason().getSchoolId();
    }
}
