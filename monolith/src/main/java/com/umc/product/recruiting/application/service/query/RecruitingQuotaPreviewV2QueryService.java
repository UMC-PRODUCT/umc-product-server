package com.umc.product.recruiting.application.service.query;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterWithSchoolsInfo;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingQuotaPreviewV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingQuotaPreviewV2Info;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicantCountV2Port;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitingQuotaPreviewV2QueryService implements GetRecruitingQuotaPreviewV2UseCase {

    private final CheckChallengerAuthorityUseCase auth;
    private final GetChapterUseCase getChapterUseCase;
    private final LoadRecruitingApplicantCountV2Port loadApplicantCountPort;

    @Override
    public RecruitingQuotaPreviewV2Info computePreview(Long gisuId, Long chapterId, Long requesterMemberId) {
        checkAccess(requesterMemberId, gisuId);

        List<ChapterWithSchoolsInfo> allChapters = getChapterUseCase.getChaptersWithSchoolsByGisuId(gisuId);
        Map<Long, Map<ChallengerTrack, Long>> applicantCountBySchool =
            loadApplicantCountPort.countSubmittedGroupBySchoolAndFirstChoice(gisuId);

        // SCHOOL_ADMIN/SCHOOL_STAFF는 본인 지부만 조회 가능
        List<ChapterWithSchoolsInfo> viewableChapters = resolveViewableChapters(
            requesterMemberId, gisuId, allChapters
        );

        List<ChapterWithSchoolsInfo> filteredChapters = chapterId != null
            ? viewableChapters.stream().filter(ch -> ch.chapterId().equals(chapterId)).toList()
            : viewableChapters;

        List<RecruitingQuotaPreviewV2Info.ChapterPreviewInfo> chapterInfos = filteredChapters.stream()
            .map(ch -> buildChapterPreview(ch, applicantCountBySchool))
            .toList();

        return new RecruitingQuotaPreviewV2Info(chapterInfos);
    }

    private void checkAccess(Long memberId, Long gisuId) {
        if (auth.isSuperAdmin(memberId) || auth.isCentralMemberInGisu(memberId, gisuId)) {
            return;
        }

        List<ChapterWithSchoolsInfo> chapters = getChapterUseCase.getChaptersWithSchoolsByGisuId(gisuId);
        boolean hasRole = chapters.stream().anyMatch(ch -> {
            if (auth.isChapterPresidentInGisu(memberId, gisuId, ch.chapterId())) return true;
            return ch.schools().stream()
                .anyMatch(s -> auth.isSchoolAdminInGisu(memberId, gisuId, s.schoolId()));
        });

        if (!hasRole) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }

    private List<ChapterWithSchoolsInfo> resolveViewableChapters(
        Long memberId,
        Long gisuId,
        List<ChapterWithSchoolsInfo> allChapters
    ) {
        if (auth.isSuperAdmin(memberId) || auth.isCentralMemberInGisu(memberId, gisuId)) {
            return allChapters;
        }
        boolean hasChapterRole = allChapters.stream()
            .anyMatch(ch -> auth.isChapterPresidentInGisu(memberId, gisuId, ch.chapterId()));
        if (hasChapterRole) {
            return allChapters;
        }
        // SCHOOL_ADMIN/SCHOOL_STAFF: 본인 지부만
        return allChapters.stream()
            .filter(ch -> ch.schools().stream()
                .anyMatch(s -> auth.isSchoolAdminInGisu(memberId, gisuId, s.schoolId())))
            .toList();
    }

    private RecruitingQuotaPreviewV2Info.ChapterPreviewInfo buildChapterPreview(
        ChapterWithSchoolsInfo chapter,
        Map<Long, Map<ChallengerTrack, Long>> applicantCountBySchool
    ) {
        List<RecruitingQuotaPreviewV2Info.SchoolPreviewInfo> schoolInfos = chapter.schools().stream()
            .map(school -> buildSchoolPreview(school, applicantCountBySchool))
            .toList();

        return new RecruitingQuotaPreviewV2Info.ChapterPreviewInfo(
            chapter.chapterId(),
            chapter.chapterName(),
            schoolInfos
        );
    }

    private RecruitingQuotaPreviewV2Info.SchoolPreviewInfo buildSchoolPreview(
        ChapterWithSchoolsInfo.SchoolInfo school,
        Map<Long, Map<ChallengerTrack, Long>> applicantCountBySchool
    ) {
        Map<ChallengerTrack, Long> counts = applicantCountBySchool.getOrDefault(school.schoolId(), Map.of());
        int[] quotas = computeQuotas(counts);

        int planApplicants = counts.getOrDefault(ChallengerTrack.PLAN, 0L).intValue();
        int designApplicants = counts.getOrDefault(ChallengerTrack.DESIGN, 0L).intValue();
        int webPeApplicants = counts.getOrDefault(ChallengerTrack.WEB_PRODUCT_ENGINEER, 0L).intValue();
        int mobilePeApplicants = counts.getOrDefault(ChallengerTrack.MOBILE_PRODUCT_ENGINEER, 0L).intValue();

        return new RecruitingQuotaPreviewV2Info.SchoolPreviewInfo(
            school.schoolId(),
            school.schoolName(),
            quotas[0], quotas[1], quotas[2], quotas[3],
            quotas[0] + quotas[1] + quotas[2] + quotas[3],
            planApplicants - quotas[0],
            designApplicants - quotas[1],
            webPeApplicants - quotas[2],
            mobilePeApplicants - quotas[3],
            (planApplicants + designApplicants + webPeApplicants + mobilePeApplicants) - (quotas[0] + quotas[1] + quotas[2] + quotas[3])
        );
    }

    // PM:Design:WebPE:MobilePE = 1:1:5:5, 기준값 = min(PM 지원자, Design 지원자)
    private int[] computeQuotas(Map<ChallengerTrack, Long> counts) {
        long planApplicants = counts.getOrDefault(ChallengerTrack.PLAN, 0L);
        long designApplicants = counts.getOrDefault(ChallengerTrack.DESIGN, 0L);

        long base = Math.min(planApplicants, designApplicants);
        if (base == 0) {
            return new int[]{0, 0, 0, 0};
        }

        return new int[]{(int) base, (int) base, (int) (5 * base), (int) (5 * base)};
    }
}
