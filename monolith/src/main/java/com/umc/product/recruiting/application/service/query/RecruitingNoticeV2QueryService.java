package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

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
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingNoticeV2QueryService implements GetRecruitingNoticeV2UseCase {

    private final GetMemberUseCase getMemberUseCase;
    private final GetGisuUseCase getGisuUseCase;
    private final GetSchoolUseCase getSchoolUseCase;
    private final LoadRecruitingSeasonPort loadSeasonPort;
    private final RecruitingNoticeV2Finder noticeFinder;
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
            .flatMap(season -> noticeFinder.findOpenRound(season, now))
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
            .map(season -> noticeFinder.listClosedRounds(season, now))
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
        RecruitingRound round = noticeFinder.getVisibleNotice(noticeId, now).getRound();
        if (!round.getSeason().getSchoolId().equals(schoolId)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_ROUND_NOT_FOUND);
        }
        return RecruitingNoticeV2Info.of(round, getSchoolUseCase.getSchoolDetail(schoolId));
    }

    private Long getApplicantSchoolId(Long memberId) {
        MemberInfo member = getMemberUseCase.getById(memberId);
        member.validateHasSchool();
        return member.schoolId();
    }
}
