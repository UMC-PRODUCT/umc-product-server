package com.umc.product.organization.application.port.service.query;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.organization.application.port.in.query.GetChapterUseCase;
import com.umc.product.organization.application.port.in.query.GetGisuUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolParticipationUseCase;
import com.umc.product.organization.application.port.in.query.GetSchoolUseCase;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterInfo;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.organization.application.port.out.SchoolParticipationPort;
import com.umc.product.organization.application.port.out.SchoolParticipationPort.SchoolSettings;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;
import com.umc.product.storage.application.port.in.query.GetFileUseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SchoolParticipationQueryService implements GetSchoolParticipationUseCase {

    private final GetGisuUseCase getGisu;
    private final GetSchoolUseCase getSchool;
    private final GetChapterUseCase getChapter;
    private final SchoolParticipationPort participation;
    private final GetFileUseCase files;

    @Override
    public List<SchoolDetailInfo> listByGisu(Long gisuId) {
        getGisu.getById(gisuId);
        return list(gisuId, participation.listSchoolIds(gisuId));
    }

    @Override
    public SchoolDetailInfo getByGisuAndSchool(Long gisuId, Long schoolId) {
        getGisu.getById(gisuId);
        if (!participation.listSchoolIds(gisuId).contains(schoolId)) {
            throw new OrganizationDomainException(OrganizationErrorCode.SCHOOL_NOT_FOUND);
        }
        return list(gisuId, Set.of(schoolId)).stream().findFirst()
            .orElseThrow(() -> new OrganizationDomainException(OrganizationErrorCode.SCHOOL_NOT_FOUND));
    }

    private List<SchoolDetailInfo> list(Long gisuId, Set<Long> schoolIds) {
        if (schoolIds.isEmpty()) {
            return List.of();
        }
        Map<Long, ChapterInfo> chapters = getChapter.getChapterMapByGisuIdsAndSchoolIds(Set.of(gisuId), schoolIds)
            .getOrDefault(gisuId, Map.of());
        Map<Long, SchoolSettings> settings = participation.listSettings(gisuId, schoolIds);
        List<String> logoIds = settings.values().stream().map(SchoolSettings::logoImageId)
            .filter(Objects::nonNull).distinct().toList();
        Map<String, String> logos = logoIds.isEmpty() ? Map.of() : files.getFileLinks(logoIds);
        return getSchool.listDetailsByIds(schoolIds).stream()
            .map(school -> toDetail(school, chapters.get(school.schoolId()), settings.get(school.schoolId()), logos))
            .toList();
    }

    private SchoolDetailInfo toDetail(SchoolDetailInfo school, ChapterInfo chapter, SchoolSettings settings,
                                       Map<String, String> logos) {
        Long chapterId = chapter == null ? null : chapter.id();
        String chapterName = chapter == null ? null : chapter.name();
        if (settings == null) {
            return new SchoolDetailInfo(chapterId, chapterName, school.schoolName(), school.shortName(),
                school.schoolId(), school.remark(), school.logoImageUrl(), school.links(), school.isActive(),
                school.createdAt(), school.updatedAt());
        }
        String logo = school.logoImageUrl();
        if (settings.logoOverridden()) {
            logo = settings.logoImageId() == null ? null : logos.get(settings.logoImageId());
        }
        return new SchoolDetailInfo(chapterId, chapterName,
            settings.schoolName() == null ? school.schoolName() : settings.schoolName(),
            settings.shortName() == null ? school.shortName() : settings.shortName(), school.schoolId(),
            settings.remark() == null ? school.remark() : settings.remark(), logo,
            settings.links() == null ? school.links() : settings.links(),
            school.isActive(), school.createdAt(), settings.updatedAt());
    }
}
