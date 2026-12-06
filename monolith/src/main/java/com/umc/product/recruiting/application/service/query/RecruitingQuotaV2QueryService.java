package com.umc.product.recruiting.application.service.query;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
import com.umc.product.recruiting.application.port.in.query.GetRecruitingQuotaV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicantCountV2Port;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonPort;
import com.umc.product.recruiting.application.port.out.LoadRecruitingSeasonTrackQuotaPort;
import com.umc.product.recruiting.domain.RecruitingSeason;
import com.umc.product.recruiting.domain.RecruitingSeasonTrackQuota;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingQuotaV2QueryService implements GetRecruitingQuotaV2UseCase {

    private final CheckPermissionUseCase checkPermissionUseCase;
    private final GetChapterUseCase getChapterUseCase;
    private final LoadRecruitingSeasonPort loadSeasonPort;
    private final LoadRecruitingSeasonTrackQuotaPort loadQuotaPort;
    private final LoadRecruitingApplicantCountV2Port loadApplicantCountPort;
    private final Clock clock;

    @Override
    public RecruitingQuotaV2Info get(Long gisuId, Long chapterId, Long requesterMemberId) {
        List<ChapterWithSchoolsInfo> allChapters = getChapterUseCase.getChaptersWithSchoolsByGisuId(gisuId);

        AuthoritySnapshot authority = checkPermissionUseCase.loadSubject(requesterMemberId).toAuthoritySnapshot();
        boolean isCentralCore = authority.isCentralCoreInGisu(gisuId);
        boolean isCentralMember = !isCentralCore && authority.isCentralMemberInGisu(gisuId);

        List<Long> editableSchoolIds = new ArrayList<>();
        List<Long> autoAssignableChapterIds = new ArrayList<>();

        if (isCentralCore) {
            allChapters.forEach(ch -> {
                ch.schools().forEach(s -> editableSchoolIds.add(s.schoolId()));
                autoAssignableChapterIds.add(ch.chapterId());
            });
        } else if (!isCentralMember) {
            for (ChapterWithSchoolsInfo chapter : allChapters) {
                if (authority.isChapterPresidentInGisu(gisuId, chapter.chapterId())) {
                    chapter.schools().forEach(s -> editableSchoolIds.add(s.schoolId()));
                    autoAssignableChapterIds.add(chapter.chapterId());
                } else {
                    for (ChapterWithSchoolsInfo.SchoolInfo school : chapter.schools()) {
                        if (authority.isSchoolAdminInGisu(gisuId, school.schoolId())) {
                            editableSchoolIds.add(school.schoolId());
                        }
                    }
                }
            }
            if (editableSchoolIds.isEmpty()) {
                throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
            }
        }

        List<RecruitingSeason> seasons = loadSeasonPort.listByGisuId(gisuId);
        Map<Long, RecruitingSeason> seasonBySchoolId = seasons.stream()
            .collect(Collectors.toMap(RecruitingSeason::getSchoolId, s -> s));

        List<Long> seasonIds = seasons.stream().map(RecruitingSeason::getId).toList();
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId = loadQuotaPort.listBySeasonIds(seasonIds);

        boolean hasAnyQuota = quotasBySeasonId.values().stream().anyMatch(list -> !list.isEmpty());
        String revision = hasAnyQuota
            ? computeRevision(gisuId, seasonBySchoolId, quotasBySeasonId)
            : null;

        Instant aggregatedAt = Instant.now(clock);
        Map<Long, Map<ChallengerTrack, Long>> applicantCountBySchool =
            loadApplicantCountPort.countSubmittedGroupBySchoolAndFirstChoice(gisuId);

        // SCHOOL_ADMIN/SCHOOL_STAFF는 본인 지부만 조회 가능
        boolean isSchoolRoleOnly = !isCentralCore && !isCentralMember
            && autoAssignableChapterIds.isEmpty() && !editableSchoolIds.isEmpty();

        List<ChapterWithSchoolsInfo> viewableChapters;
        if (isSchoolRoleOnly) {
            Set<Long> editableSchoolIdSet = new HashSet<>(editableSchoolIds);
            viewableChapters = allChapters.stream()
                .filter(ch -> ch.schools().stream().anyMatch(s -> editableSchoolIdSet.contains(s.schoolId())))
                .toList();
        } else {
            viewableChapters = allChapters;
        }

        List<ChapterWithSchoolsInfo> filteredChapters = chapterId != null
            ? viewableChapters.stream().filter(ch -> ch.chapterId().equals(chapterId)).toList()
            : viewableChapters;

        List<RecruitingQuotaV2Info.ChapterQuotaInfo> chapterInfos = filteredChapters.stream()
            .map(ch -> buildChapterInfo(ch, seasonBySchoolId, quotasBySeasonId, applicantCountBySchool))
            .toList();

        long totalPlan = sumTrack(applicantCountBySchool, ChallengerTrack.PLAN);
        long totalDesign = sumTrack(applicantCountBySchool, ChallengerTrack.DESIGN);
        long totalWebPe = sumTrack(applicantCountBySchool, ChallengerTrack.WEB_PRODUCT_ENGINEER);
        long totalMobilePe = sumTrack(applicantCountBySchool, ChallengerTrack.MOBILE_PRODUCT_ENGINEER);

        return new RecruitingQuotaV2Info(
            new RecruitingQuotaV2Info.TrackApplicantCount(totalPlan, totalDesign, totalWebPe, totalMobilePe),
            aggregatedAt,
            chapterInfos,
            revision,
            editableSchoolIds,
            autoAssignableChapterIds
        );
    }

    private RecruitingQuotaV2Info.ChapterQuotaInfo buildChapterInfo(
        ChapterWithSchoolsInfo chapter,
        Map<Long, RecruitingSeason> seasonBySchoolId,
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId,
        Map<Long, Map<ChallengerTrack, Long>> applicantCountBySchool
    ) {
        List<RecruitingQuotaV2Info.SchoolQuotaInfo> schoolInfos = chapter.schools().stream()
            .map(school -> buildSchoolInfo(school, seasonBySchoolId, quotasBySeasonId))
            .toList();

        long chapterPlan = sumSchoolTrack(chapter.schools(), applicantCountBySchool, ChallengerTrack.PLAN);
        long chapterDesign = sumSchoolTrack(chapter.schools(), applicantCountBySchool, ChallengerTrack.DESIGN);
        long chapterWebPe = sumSchoolTrack(chapter.schools(), applicantCountBySchool, ChallengerTrack.WEB_PRODUCT_ENGINEER);
        long chapterMobilePe = sumSchoolTrack(chapter.schools(), applicantCountBySchool, ChallengerTrack.MOBILE_PRODUCT_ENGINEER);

        return new RecruitingQuotaV2Info.ChapterQuotaInfo(
            chapter.chapterId(),
            chapter.chapterName(),
            new RecruitingQuotaV2Info.TrackApplicantCount(chapterPlan, chapterDesign, chapterWebPe, chapterMobilePe),
            schoolInfos
        );
    }

    private RecruitingQuotaV2Info.SchoolQuotaInfo buildSchoolInfo(
        ChapterWithSchoolsInfo.SchoolInfo school,
        Map<Long, RecruitingSeason> seasonBySchoolId,
        Map<Long, List<RecruitingSeasonTrackQuota>> quotasBySeasonId
    ) {
        RecruitingSeason season = seasonBySchoolId.get(school.schoolId());
        if (season == null) {
            return new RecruitingQuotaV2Info.SchoolQuotaInfo(
                school.schoolId(), school.schoolName(), 0, 0, 0, 0, 0, false, null
            );
        }

        List<RecruitingSeasonTrackQuota> quotas = quotasBySeasonId.getOrDefault(season.getId(), List.of());
        if (quotas.isEmpty()) {
            return new RecruitingQuotaV2Info.SchoolQuotaInfo(
                school.schoolId(), school.schoolName(), 0, 0, 0, 0, 0, false, null
            );
        }

        Map<ChallengerTrack, Integer> quotaMap = quotas.stream()
            .collect(Collectors.toMap(RecruitingSeasonTrackQuota::getTrack, RecruitingSeasonTrackQuota::getTargetCount));

        int plan = quotaMap.getOrDefault(ChallengerTrack.PLAN, 0);
        int design = quotaMap.getOrDefault(ChallengerTrack.DESIGN, 0);
        int webPe = quotaMap.getOrDefault(ChallengerTrack.WEB_PRODUCT_ENGINEER, 0);
        int mobilePe = quotaMap.getOrDefault(ChallengerTrack.MOBILE_PRODUCT_ENGINEER, 0);

        Instant lastModifiedAt = quotas.stream()
            .map(RecruitingSeasonTrackQuota::getUpdatedAt)
            .filter(Objects::nonNull)
            .max(Comparator.naturalOrder())
            .orElse(null);

        return new RecruitingQuotaV2Info.SchoolQuotaInfo(
            school.schoolId(), school.schoolName(),
            plan, design, webPe, mobilePe,
            plan + design + webPe + mobilePe,
            true,
            lastModifiedAt
        );
    }

    private long sumTrack(Map<Long, Map<ChallengerTrack, Long>> countBySchool, ChallengerTrack track) {
        return countBySchool.values().stream()
            .mapToLong(m -> m.getOrDefault(track, 0L))
            .sum();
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

    private long sumSchoolTrack(
        List<ChapterWithSchoolsInfo.SchoolInfo> schools,
        Map<Long, Map<ChallengerTrack, Long>> countBySchool,
        ChallengerTrack track
    ) {
        return schools.stream()
            .mapToLong(s -> countBySchool.getOrDefault(s.schoolId(), Map.of()).getOrDefault(track, 0L))
            .sum();
    }
}
