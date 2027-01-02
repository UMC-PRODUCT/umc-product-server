package com.umc.product.recruiting.application.service.query;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationFormStatus;
import com.umc.product.recruiting.domain.enums.RecruitingRoundStatus;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 지원자 탭에 보이는 공고를 찾는다: 진행 중 1건 고르기, 마감 목록, 공고 하나가 탭에 보이는지.
 * 학교 범위: 공고 본문·양식 조회는 {@link #getVisibleNoticeOfSchool}로 404, 지원 가능 여부·제출은 정책의 NOT_MY_SCHOOL 사유.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecruitingNoticeV2Finder {

    private static final Comparator<RecruitingRound> CLOSING_SOONEST = Comparator
        .comparing(RecruitingRound::getDocumentEndAt, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(RecruitingRound::getId);
    private static final Comparator<RecruitingRound> CLOSED_MOST_RECENTLY = Comparator
        .comparing(RecruitingRound::getDocumentEndAt, Comparator.nullsLast(Comparator.<Instant>reverseOrder()))
        .thenComparing(RecruitingRound::getId, Comparator.reverseOrder());

    private final GetGisuUseCase getGisuUseCase;
    private final LoadRecruitingApplicationFormPort loadApplicationFormPort;

    /**
     * 시즌에서 지금 접수 중인 공고 1건. 여러 건이면 먼저 만든 공고를 고른다.
     */
    public Optional<RecruitingRound> findOpenRound(RecruitingSeason season, Instant now) {
        List<RecruitingRound> openRounds = openRoundsOf(loadApplicationFormPort.listActiveBySeasonId(season.getId()), now);
        if (openRounds.size() > 1) {
            log.warn(
                "진행 중인 리크루팅 공고가 여러 건이라 먼저 만든 공고를 보여줍니다. seasonId={}, roundIds={}",
                season.getId(),
                openRounds.stream().map(RecruitingRound::getId).toList()
            );
        }
        return openRounds.stream().findFirst();
    }

    /**
     * 시즌에서 마감된 공고(초안 제외)를 표시 순서대로.
     */
    public List<RecruitingRound> listClosedRounds(RecruitingSeason season, Instant now) {
        return closedRoundsOf(loadApplicationFormPort.listActiveBySeasonId(season.getId()), now);
    }

    /**
     * 기수 전체 학교의 공고 중 로그인하지 않은 사람에게 보여 줄 공고. 시즌(학교)마다 로그인 탭과 같은 규칙으로 고른다.
     * 진행 중은 학교마다 1건을 마감 임박순으로, 마감은 최근 마감순으로 정렬한다. 같으면 회차 ID 순이다.
     */
    public List<RecruitingRound> listPublicRounds(Long gisuId, RecruitingNoticeStatus status, Instant now) {
        Map<Long, List<RecruitingApplicationForm>> noticesBySeason = loadApplicationFormPort.listActiveByGisuId(gisuId)
            .stream()
            .collect(Collectors.groupingBy(form -> form.getRound().getSeason().getId()));
        return switch (status) {
            case OPEN -> noticesBySeason.values().stream()
                .flatMap(seasonNotices -> openRoundsOf(seasonNotices, now).stream().limit(1))
                .sorted(CLOSING_SOONEST)
                .toList();
            case CLOSED -> noticesBySeason.values().stream()
                .flatMap(seasonNotices -> closedRoundsOf(seasonNotices, now).stream())
                .sorted(CLOSED_MOST_RECENTLY)
                .toList();
        };
    }

    /**
     * 한 시즌의 공고 중 지금 접수 중인 공고를 먼저 만든 순서로. 탭에는 첫 공고만 보인다.
     * 이미 읽어 온 공고에도 같은 규칙을 쓰려고 조회와 나눴다. 공고는 모두 같은 시즌이어야 한다.
     * 여러 건일 때 남기는 경고는 자기 학교만 보는 로그인 탭({@link #findOpenRound})에서만 남긴다.
     * 비로그인 목록은 요청마다 모든 학교를 보므로 여기서 남기면 방문마다 쌓인다.
     */
    private List<RecruitingRound> openRoundsOf(List<RecruitingApplicationForm> seasonNotices, Instant now) {
        return seasonNotices.stream()
            .filter(form -> form.isAcceptingAt(now))
            .map(RecruitingApplicationForm::getRound)
            .sorted(RecruitingRound.EARLIEST_CREATED)
            .toList();
    }

    /**
     * 한 시즌의 공고 중 마감된 공고(초안 제외)를 표시 순서대로 고른다.
     */
    private List<RecruitingRound> closedRoundsOf(List<RecruitingApplicationForm> seasonNotices, Instant now) {
        return seasonNotices.stream()
            .filter(RecruitingNoticeV2Finder::isPublished)
            .map(RecruitingApplicationForm::getRound)
            .filter(round -> round.isClosedAt(now))
            .sorted(RecruitingRound.DISPLAY_ORDER)
            .toList();
    }

    /**
     * 탭에 보이는 공고의 지원 양식(회차 포함). 오늘 기수의 공고이고, 초안이 아니며, 마감됐거나 진행 중으로 고른 공고여야 한다.
     * 학교는 보지 않는다.
     *
     * @throws RecruitingDomainException 보이지 않는 공고면 404 RECRUITING_ROUND_NOT_FOUND
     */
    public RecruitingApplicationForm getVisibleNotice(Long noticeId, Instant now) {
        Long gisuId = getGisuUseCase.findGisuByDate(now)
            .map(GisuInfo::gisuId)
            .orElseThrow(RecruitingNoticeV2Finder::noticeNotFound);
        RecruitingApplicationForm form = loadApplicationFormPort.findActiveByRoundId(noticeId)
            .filter(found -> found.getRound().getSeason().getGisuId().equals(gisuId))
            .orElseThrow(RecruitingNoticeV2Finder::noticeNotFound);
        RecruitingRound round = form.getRound();
        boolean visible = isPublished(form)
            && (round.isClosedAt(now) || isShownAsOpenNotice(round, now));
        if (!visible) {
            throw noticeNotFound();
        }
        return form;
    }

    /**
     * 이 학교 회원에게 보이는 공고의 지원 양식(회차 포함). 다른 학교 공고는 보이지 않는 공고처럼 404다.
     *
     * @throws RecruitingDomainException 보이지 않거나 다른 학교 공고면 404 RECRUITING_ROUND_NOT_FOUND
     */
    public RecruitingApplicationForm getVisibleNoticeOfSchool(Long noticeId, Long schoolId, Instant now) {
        RecruitingApplicationForm notice = getVisibleNotice(noticeId, now);
        if (!notice.getRound().getSeason().getSchoolId().equals(schoolId)) {
            throw noticeNotFound();
        }
        return notice;
    }

    /**
     * 진행 중 공고는 /open이 보여주는 공고일 때만 연다. 진행 중이 여러 건이면 고르지 않은 공고는 탭에 없으므로 숨긴다.
     */
    private boolean isShownAsOpenNotice(RecruitingRound round, Instant now) {
        return findOpenRound(round.getSeason(), now)
            .map(openRound -> openRound.getId().equals(round.getId()))
            .orElse(false);
    }

    /**
     * 초안이 아니다: 회차와 지원 양식 둘 다 DRAFT가 아니다. 지원 양식이 없는 회차는 조회 쿼리에서 이미 빠진다.
     */
    private static boolean isPublished(RecruitingApplicationForm form) {
        return form.getRound().getStatus() != RecruitingRoundStatus.DRAFT
            && form.getStatus() != RecruitingApplicationFormStatus.DRAFT;
    }

    private static RecruitingDomainException noticeNotFound() {
        return new RecruitingDomainException(RecruitingErrorCode.RECRUITING_ROUND_NOT_FOUND);
    }
}
