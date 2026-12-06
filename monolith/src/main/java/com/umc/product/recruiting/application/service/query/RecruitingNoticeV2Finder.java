package com.umc.product.recruiting.application.service.query;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.dto.gisu.GisuInfo;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationFormPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.domain.RecruitingApplicationForm;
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

    private final GetGisuUseCase getGisuUseCase;
    private final LoadRecruitingRoundPort loadRoundPort;
    private final LoadRecruitingApplicationFormPort loadApplicationFormPort;

    /**
     * 시즌에서 지금 접수 중인 공고 1건. 여러 건이면 먼저 만든 공고를 고른다.
     */
    public Optional<RecruitingRound> findOpenRound(RecruitingSeason season, Instant now) {
        List<RecruitingRound> rounds = loadRoundPort.listBySeasonId(season.getId());
        if (rounds.isEmpty()) {
            return Optional.empty();
        }

        Map<Long, RecruitingApplicationFormStatus> formStatusByRoundId = formStatusByRoundId(rounds);
        List<RecruitingRound> openRounds = rounds.stream()
            .filter(round -> round.isLocalApplicationPeriodOpenAt(now, formStatusByRoundId.get(round.getId())))
            .sorted(RecruitingRound.EARLIEST_CREATED)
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

    /**
     * 시즌에서 마감된 공고(초안 제외)를 표시 순서대로.
     */
    public List<RecruitingRound> listClosedRounds(RecruitingSeason season, Instant now) {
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
        RecruitingRound round = loadRoundPort.findById(noticeId)
            .filter(found -> found.getSeason().getGisuId().equals(gisuId))
            .orElseThrow(RecruitingNoticeV2Finder::noticeNotFound);
        RecruitingApplicationForm form = loadApplicationFormPort.findByRoundId(noticeId)
            .orElseThrow(RecruitingNoticeV2Finder::noticeNotFound);
        boolean visible = isPublished(round, form.getStatus())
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
     * 초안이 아니다: 회차와 지원 양식이 모두 있고 둘 다 DRAFT가 아니다(v1 공개 목록과 같은 기준).
     */
    private static boolean isPublished(RecruitingRound round, RecruitingApplicationFormStatus formStatus) {
        return round.getStatus() != RecruitingRoundStatus.DRAFT
            && formStatus != null
            && formStatus != RecruitingApplicationFormStatus.DRAFT;
    }

    private Map<Long, RecruitingApplicationFormStatus> formStatusByRoundId(List<RecruitingRound> rounds) {
        return loadApplicationFormPort
            .listByRoundIds(rounds.stream().map(RecruitingRound::getId).toList())
            .stream()
            .collect(Collectors.toMap(form -> form.getRound().getId(), RecruitingApplicationForm::getStatus));
    }

    private static RecruitingDomainException noticeNotFound() {
        return new RecruitingDomainException(RecruitingErrorCode.RECRUITING_ROUND_NOT_FOUND);
    }
}
