package com.umc.product.recruiting.application.service.query;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.application.port.in.query.ListPublicRecruitingNoticesV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeCardV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingPublicNoticesV2Info;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;
import com.umc.product.recruiting.domain.RecruitingRound;

import lombok.RequiredArgsConstructor;

/**
 * 로그인하지 않은 사람이 보는 전체 학교 공고 목록. 회원을 읽지 않고, 학교는 그 페이지의 학교만 한 번에 읽는다.
 * 쿼리는 페이지와 학교 수에 상관없이 기수 · 공고 · 학교(조직 모듈의 학교 상세 조회) 순서로 고정이다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingPublicNoticeV2QueryService implements ListPublicRecruitingNoticesV2UseCase {

    static final int PAGE_SIZE = 6;

    private final GetGisuUseCase getGisuUseCase;
    private final RecruitingNoticeV2Finder noticeFinder;
    private final RecruitingApplicationSchoolReader schoolReader;
    private final Clock clock;

    @Override
    public RecruitingPublicNoticesV2Info listPublicNotices(RecruitingNoticeStatus status, int requestedPage) {
        Instant now = Instant.now(clock);
        Optional<GisuInfo> currentGisu = getGisuUseCase.findGisuByDate(now);
        if (currentGisu.isEmpty()) {
            return RecruitingPublicNoticesV2Info.withoutGisu();
        }
        GisuInfo gisu = currentGisu.get();
        List<RecruitingRound> rounds = noticeFinder.listPublicRounds(gisu.gisuId(), status, now);
        int totalPages = (rounds.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = Math.clamp(requestedPage, 1, Math.max(totalPages, 1));
        List<RecruitingRound> pageRounds = rounds.subList(
            Math.min((page - 1) * PAGE_SIZE, rounds.size()),
            Math.min(page * PAGE_SIZE, rounds.size())
        );
        Map<Long, SchoolDetailInfo> schools = schoolReader.readBySchoolId(pageRounds.stream()
            .map(round -> round.getSeason().getSchoolId())
            .collect(Collectors.toSet()));
        List<RecruitingNoticeCardV2Info> notices = pageRounds.stream()
            .map(round -> RecruitingNoticeCardV2Info.of(round, schools.get(round.getSeason().getSchoolId())))
            .toList();
        return RecruitingPublicNoticesV2Info.of(gisu, notices, page, totalPages);
    }
}
