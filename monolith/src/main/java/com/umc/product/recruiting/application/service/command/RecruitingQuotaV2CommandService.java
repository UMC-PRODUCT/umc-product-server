package com.umc.product.recruiting.application.service.command;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import com.umc.product.authorization.application.port.in.CheckPermissionUseCase;
import com.umc.product.authorization.domain.AuthoritySnapshot;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterWithSchoolsInfo;
import com.umc.product.organization.application.port.out.query.LoadGisuPort;
import com.umc.product.recruiting.application.port.in.command.SaveRecruitingQuotaV2UseCase;
import com.umc.product.recruiting.application.port.in.command.dto.SaveRecruitingQuotaV2Command;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingChapterQuotaPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingRoundPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonTrackQuotaPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingChapterQuotaPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.SaveRecruitingSeasonTrackQuotaPort;
import com.umc.product.recruiting.domain.RecruitingChapterQuota;
import com.umc.product.recruiting.domain.RecruitingRound;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.RecruitingSeasonTrackQuota;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class RecruitingQuotaV2CommandService implements SaveRecruitingQuotaV2UseCase {

    private static final List<ChallengerTrack> QUOTA_TRACKS = List.of(
        ChallengerTrack.PLAN,
        ChallengerTrack.DESIGN,
        ChallengerTrack.WEB_PRODUCT_ENGINEER,
        ChallengerTrack.MOBILE_PRODUCT_ENGINEER
    );

    private final CheckPermissionUseCase checkPermissionUseCase;
    private final GetChapterUseCase getChapterUseCase;
    private final LoadGisuPort loadGisuPort;
    private final LoadRecruitingSeasonPort loadSeasonPort;
    private final SaveRecruitingSeasonPort saveSeasonPort;
    private final LoadRecruitingSeasonTrackQuotaPort loadQuotaPort;
    private final SaveRecruitingSeasonTrackQuotaPort saveQuotaPort;
    private final LoadRecruitingRoundPort loadRoundPort;
    private final LoadRecruitingApplicationPort loadApplicationPort;
    private final LoadRecruitingChapterQuotaPort loadChapterQuotaPort;
    private final SaveRecruitingChapterQuotaPort saveChapterQuotaPort;

    @Override
    public void save(SaveRecruitingQuotaV2Command command) {
        loadGisuPort.getByIdForUpdate(command.gisuId());

        List<ChapterWithSchoolsInfo> allChapters =
            getChapterUseCase.getChaptersWithSchoolsByGisuId(command.gisuId());

        AuthoritySnapshot authority = checkPermissionUseCase.loadSubject(command.requesterMemberId()).toAuthoritySnapshot();
        Set<Long> editableSchoolIds = resolveEditableSchoolIds(command.gisuId(), allChapters, authority);

        validateAllSchoolsEditable(command.schools(), editableSchoolIds);
        checkRevision(command);

        Map<Long, RecruitingSeason> seasonBySchoolId = loadSeasonPort.listByGisuId(command.gisuId())
            .stream()
            .collect(Collectors.toMap(RecruitingSeason::getSchoolId, s -> s));

        for (SaveRecruitingQuotaV2Command.SchoolQuotaEntry entry : command.schools()) {
            RecruitingSeason season = seasonBySchoolId.get(entry.schoolId());
            if (season != null) {
                List<RecruitingSeasonTrackQuota> currentQuotas =
                    loadQuotaPort.listBySeasonIdForUpdate(season.getId());
                if (!currentQuotas.isEmpty()) {
                    validateQuotaTracksCoverRounds(season.getId(), entry);
                    validateTargetsNotBelowUsage(season.getId(), currentQuotas, entry);
                }
            } else {
                season = saveSeasonPort.save(RecruitingSeason.create(command.gisuId(), entry.schoolId()));
                seasonBySchoolId.put(entry.schoolId(), season);
            }
            saveQuotaPort.deleteAllBySeasonId(season.getId());
            saveQuotaPort.saveAll(buildQuotas(season, entry));
        }

        updateChapterQuotas(command.gisuId(), allChapters, seasonBySchoolId);
    }

    private Set<Long> resolveEditableSchoolIds(
        Long gisuId,
        List<ChapterWithSchoolsInfo> allChapters,
        AuthoritySnapshot authority
    ) {
        if (authority.isCentralCoreInGisu(gisuId)) {
            return allChapters.stream()
                .flatMap(ch -> ch.schools().stream())
                .map(ChapterWithSchoolsInfo.SchoolInfo::schoolId)
                .collect(Collectors.toSet());
        }

        Set<Long> editable = new HashSet<>();
        for (ChapterWithSchoolsInfo chapter : allChapters) {
            if (authority.isChapterPresidentInGisu(gisuId, chapter.chapterId())) {
                chapter.schools().forEach(s -> editable.add(s.schoolId()));
            } else {
                chapter.schools().forEach(s -> {
                    if (authority.isSchoolAdminInGisu(gisuId, s.schoolId())) {
                        editable.add(s.schoolId());
                    }
                });
            }
        }

        if (editable.isEmpty()) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
        return editable;
    }

    private void validateAllSchoolsEditable(
        List<SaveRecruitingQuotaV2Command.SchoolQuotaEntry> schools,
        Set<Long> editableSchoolIds
    ) {
        boolean hasUneditable = schools.stream()
            .anyMatch(s -> !editableSchoolIds.contains(s.schoolId()));
        if (hasUneditable) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }

    private void checkRevision(SaveRecruitingQuotaV2Command command) {
        List<RecruitingSeason> seasons = loadSeasonPort.listByGisuId(command.gisuId());
        if (seasons.isEmpty()) {
            return;
        }

        Map<Long, RecruitingSeason> seasonBySchoolId = seasons.stream()
            .collect(Collectors.toMap(RecruitingSeason::getSchoolId, s -> s));
        List<Long> seasonIds = seasons.stream().map(RecruitingSeason::getId).toList();
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId = loadQuotaPort.listBySeasonIds(seasonIds);

        boolean hasAnyQuota = quotasBySeasonId.values().stream().anyMatch(list -> !list.isEmpty());
        if (!hasAnyQuota) {
            return;
        }

        String currentRevision = computeRevision(command.gisuId(), seasonBySchoolId, quotasBySeasonId);
        if (!Objects.equals(command.revision(), currentRevision)) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_QUOTA_REVISION_CONFLICT);
        }
    }

    private String computeRevision(
        Long gisuId,
        Map<Long, RecruitingSeason> seasonBySchoolId,
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId
    ) {
        String source = gisuId + ":" + seasonBySchoolId.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .flatMap(e -> quotasBySeasonId.getOrDefault(e.getValue().getId(), List.of()).stream()
                .sorted(Comparator.comparing(q -> q.getTrack().name()))
                .map(q -> e.getKey() + ":" + q.getTrack().name() + ":" + q.getTargetCount()))
            .collect(Collectors.joining(","));
        return DigestUtils.md5DigestAsHex(source.getBytes(StandardCharsets.UTF_8));
    }

    private void validateQuotaTracksCoverRounds(
        Long seasonId,
        SaveRecruitingQuotaV2Command.SchoolQuotaEntry entry
    ) {
        Set<ChallengerTrack> quotaTracks = new HashSet<>();
        if (entry.plan() > 0) quotaTracks.add(ChallengerTrack.PLAN);
        if (entry.design() > 0) quotaTracks.add(ChallengerTrack.DESIGN);
        if (entry.webPe() > 0) quotaTracks.add(ChallengerTrack.WEB_PRODUCT_ENGINEER);
        if (entry.mobilePe() > 0) quotaTracks.add(ChallengerTrack.MOBILE_PRODUCT_ENGINEER);

        boolean unsupportedRoundExists = loadRoundPort.listBySeasonId(seasonId).stream()
            .map(RecruitingRound::getRecruitableTracks)
            .anyMatch(tracks -> !quotaTracks.containsAll(tracks));
        if (unsupportedRoundExists) {
            throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_ROUND_TRACK_NOT_IN_SEASON);
        }
    }

    private void validateTargetsNotBelowUsage(
        Long seasonId,
        List<RecruitingSeasonTrackQuota> currentQuotas,
        SaveRecruitingQuotaV2Command.SchoolQuotaEntry entry
    ) {
        Map<ChallengerTrack, Integer> targetByTrack = Map.of(
            ChallengerTrack.PLAN, entry.plan(),
            ChallengerTrack.DESIGN, entry.design(),
            ChallengerTrack.WEB_PRODUCT_ENGINEER, entry.webPe(),
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER, entry.mobilePe()
        );
        for (RecruitingSeasonTrackQuota currentQuota : currentQuotas) {
            long usedCount = loadApplicationPort.countReservedOrRegisteredBySeasonIdAndTrack(
                seasonId,
                currentQuota.getTrack()
            );
            int targetCount = targetByTrack.getOrDefault(currentQuota.getTrack(), 0);
            if (targetCount < usedCount) {
                throw new RecruitingDomainException(RecruitingErrorCode.RECRUITING_QUOTA_BELOW_RESERVED);
            }
        }
    }

    private List<RecruitingSeasonTrackQuota> buildQuotas(
        RecruitingSeason season,
        SaveRecruitingQuotaV2Command.SchoolQuotaEntry entry
    ) {
        Map<ChallengerTrack, Integer> trackValues = Map.of(
            ChallengerTrack.PLAN, entry.plan(),
            ChallengerTrack.DESIGN, entry.design(),
            ChallengerTrack.WEB_PRODUCT_ENGINEER, entry.webPe(),
            ChallengerTrack.MOBILE_PRODUCT_ENGINEER, entry.mobilePe()
        );
        return QUOTA_TRACKS.stream()
            .map(track -> RecruitingSeasonTrackQuota.create(season, track, trackValues.get(track)))
            .toList();
    }

    private void updateChapterQuotas(
        Long gisuId,
        List<ChapterWithSchoolsInfo> allChapters,
        Map<Long, RecruitingSeason> seasonBySchoolId
    ) {
        List<Long> allSeasonIds = seasonBySchoolId.values().stream()
            .map(RecruitingSeason::getId)
            .toList();
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId = loadQuotaPort.listBySeasonIds(allSeasonIds);

        for (ChapterWithSchoolsInfo chapter : allChapters) {
            int chapterTotal = chapter.schools().stream()
                .mapToInt(school -> {
                    RecruitingSeason season = seasonBySchoolId.get(school.schoolId());
                    if (season == null) return 0;
                    return quotasBySeasonId.getOrDefault(season.getId(), List.of())
                        .stream()
                        .mapToInt(RecruitingSeasonTrackQuota::getTargetCount)
                        .sum();
                })
                .sum();

            loadChapterQuotaPort.findByGisuIdAndChapterId(gisuId, chapter.chapterId())
                .ifPresentOrElse(
                    existing -> existing.updateTotalTargetCount(chapterTotal),
                    () -> saveChapterQuotaPort.save(
                        RecruitingChapterQuota.create(gisuId, chapter.chapterId(), chapterTotal)
                    )
                );
        }
    }
}
