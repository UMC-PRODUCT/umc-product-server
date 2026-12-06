package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.member.application.port.in.query.GetMemberUseCase;
import com.umc.product.member.application.port.in.query.dto.MemberInfo;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingNoticeV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticeV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticesV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingOpenNoticeV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationFormStatus;
import com.umc.product.recruiting.domain.enums.RecruitingRoundStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingNoticeV2QueryService implements GetRecruitingNoticeV2UseCase {

    /**
     * 진행 중인 공고는 하나여야 하지만, 여러 건이면 먼저 만든 공고를 보여준다.
     */
    private static final Comparator<RecruitingRound> EARLIEST_CREATED = Comparator
        .comparing(RecruitingRound::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(RecruitingRound::getId);

    private final GetMemberUseCase getMemberUseCase;
    private final GetGisuUseCase getGisuUseCase;
    private final GetSchoolUseCase getSchoolUseCase;
    private final LoadRecruitingSeasonPort loadSeasonPort;
    private final LoadRecruitingRoundPort loadRoundPort;
    private final LoadRecruitingApplicationFormPort loadApplicationFormPort;
    private final Clock clock;

    @Override
    public RecruitingOpenNoticeV2Info getOpenNotice(Long memberId) {
        Instant now = Instant.now(clock);
        Long schoolId = getApplicantSchoolId(memberId);
        Optional<GisuInfo> currentGisu = getGisuUseCase.findGisuByDate(now);
        if (currentGisu.isEmpty()) {
            return RecruitingOpenNoticeV2Info.withoutGisu();
        }

        GisuInfo gisu = currentGisu.get();
        return loadSeasonPort.findByGisuIdAndSchoolId(gisu.gisuId(), schoolId)
            .flatMap(season -> findOpenRound(season, now))
            .map(round -> RecruitingNoticeV2Info.of(round, getSchoolUseCase.getSchoolDetail(schoolId)))
            .map(notice -> RecruitingOpenNoticeV2Info.of(gisu, notice))
            .orElseGet(() -> RecruitingOpenNoticeV2Info.withoutNotice(gisu));
    }

    @Override
    public RecruitingClosedNoticesV2Info getClosedNotices(Long memberId) {
        Instant now = Instant.now(clock);
        Long schoolId = getApplicantSchoolId(memberId);
        Optional<GisuInfo> currentGisu = getGisuUseCase.findGisuByDate(now);
        if (currentGisu.isEmpty()) {
            return RecruitingClosedNoticesV2Info.withoutGisu();
        }

        GisuInfo gisu = currentGisu.get();
        List<RecruitingRound> closedRounds = loadSeasonPort.findByGisuIdAndSchoolId(gisu.gisuId(), schoolId)
            .map(season -> findClosedRounds(season, now))
            .orElseGet(List::of);
        if (closedRounds.isEmpty()) {
            return RecruitingClosedNoticesV2Info.of(gisu, List.of());
        }

        SchoolDetailInfo school = getSchoolUseCase.getSchoolDetail(schoolId);
        return RecruitingClosedNoticesV2Info.of(
            gisu,
            closedRounds.stream().map(round -> RecruitingClosedNoticeV2Info.of(round, school)).toList()
        );
    }

    @Override
    public RecruitingNoticeV2Info getNotice(Long memberId, Long noticeId) {
        Instant now = Instant.now(clock);
        Long schoolId = getApplicantSchoolId(memberId);
        Long gisuId = getGisuUseCase.findGisuByDate(now)
            .map(GisuInfo::gisuId)
            .orElseThrow(RecruitingNoticeV2QueryService::noticeNotFound);
        RecruitingRound round = loadRoundPort.findById(noticeId)
            .filter(found -> isInApplicantScope(found.getSeason(), schoolId, gisuId))
            .orElseThrow(RecruitingNoticeV2QueryService::noticeNotFound);
        RecruitingApplicationFormStatus formStatus = loadApplicationFormPort.findByRoundId(noticeId)
            .map(RecruitingApplicationForm::getStatus)
            .orElseThrow(RecruitingNoticeV2QueryService::noticeNotFound);
        boolean visible = isPublished(round, formStatus)
            && (round.isClosedAt(now) || isShownAsOpenNotice(round, now));
        if (!visible) {
            throw noticeNotFound();
        }
        return RecruitingNoticeV2Info.of(round, getSchoolUseCase.getSchoolDetail(schoolId));
    }

    /**
     * 진행 중 공고는 /open이 보여주는 공고일 때만 본문을 연다. 진행 중이 여러 건이면 고르지 않은 공고는 탭에 없으므로 숨긴다.
     */
    private boolean isShownAsOpenNotice(RecruitingRound round, Instant now) {
        return findOpenRound(round.getSeason(), now)
            .map(openRound -> openRound.getId().equals(round.getId()))
            .orElse(false);
    }

    /**
     * 목록과 같은 범위: 내 학교의 오늘 기수 공고만 본문을 보여준다.
     */
    private static boolean isInApplicantScope(RecruitingSeason season, Long schoolId, Long gisuId) {
        return season.getSchoolId().equals(schoolId) && season.getGisuId().equals(gisuId);
    }

    private static RecruitingDomainException noticeNotFound() {
        return new RecruitingDomainException(RecruitingErrorCode.RECRUITING_ROUND_NOT_FOUND);
    }

    /**
     * 초안이 아니다: 회차와 지원 양식이 모두 있고 둘 다 DRAFT가 아니다(v1 공개 목록과 같은 기준).
     */
    private static boolean isPublished(RecruitingRound round, RecruitingApplicationFormStatus formStatus) {
        return round.getStatus() != RecruitingRoundStatus.DRAFT
            && formStatus != null
            && formStatus != RecruitingApplicationFormStatus.DRAFT;
    }

    private List<RecruitingRound> findClosedRounds(RecruitingSeason season, Instant now) {
        List<RecruitingRound> rounds = loadRoundPort.listBySeasonId(season.getId());
        if (rounds.isEmpty()) {
            return List.of();
        }
        Map<Long, RecruitingApplicationFormStatus> formStatusByRoundId = formStatusByRoundId(rounds);
        return rounds.stream()
            .filter(round -> isPublished(round, formStatusByRoundId.get(round.getId())))
            .filter(round -> round.isClosedAt(now))
            .sorted(RecruitingRound.DISPLAY_ORDER)
            .toList();
    }

    private Map<Long, RecruitingApplicationFormStatus> formStatusByRoundId(List<RecruitingRound> rounds) {
        return loadApplicationFormPort
            .listByRoundIds(rounds.stream().map(RecruitingRound::getId).toList())
            .stream()
            .collect(Collectors.toMap(form -> form.getRound().getId(), RecruitingApplicationForm::getStatus));
    }

    private Long getApplicantSchoolId(Long memberId) {
        MemberInfo member = getMemberUseCase.getById(memberId);
        member.validateHasSchool();
        return member.schoolId();
    }

    private Optional<RecruitingRound> findOpenRound(RecruitingSeason season, Instant now) {
        List<RecruitingRound> rounds = loadRoundPort.listBySeasonId(season.getId());
        if (rounds.isEmpty()) {
            return Optional.empty();
        }

        Map<Long, RecruitingApplicationFormStatus> formStatusByRoundId = formStatusByRoundId(rounds);
        List<RecruitingRound> openRounds = rounds.stream()
            .filter(round -> round.isLocalApplicationPeriodOpenAt(now, formStatusByRoundId.get(round.getId())))
            .sorted(EARLIEST_CREATED)
            .toList();

        if (openRounds.size() > 1) {
            log.warn(
                "진행 중인 리크루팅 공고가 여러 건이라 먼저 만든 공고를 보여줍니다. seasonId={}, roundIds={}",
                season.getId(),
                openRounds.stream().map(RecruitingRound::getId).toList()
            );
        }
        return openRounds.stream().findFirst();
    }
}
