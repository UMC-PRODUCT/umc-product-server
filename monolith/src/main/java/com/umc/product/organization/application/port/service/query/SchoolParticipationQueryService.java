package com.umc.product.organization.application.port.service.query;

import java.util.List;
import java.util.Map;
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
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SchoolParticipationQueryService implements GetSchoolParticipationUseCase {

    private final GetGisuUseCase getGisu;
    private final GetSchoolUseCase getSchool;
    private final GetChapterUseCase getChapter;
    private final SchoolParticipationPort participation;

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
        return getSchool.listDetailsByIds(schoolIds).stream()
            .map(school -> withChapter(school, chapters.get(school.schoolId())))
            .toList();
    }

    private SchoolDetailInfo withChapter(SchoolDetailInfo school, ChapterInfo chapter) {
        return new SchoolDetailInfo(chapter == null ? null : chapter.id(), chapter == null ? null : chapter.name(),
            school.schoolName(), school.shortName(), school.schoolId(), school.remark(), school.logoImageUrl(),
            school.links(), school.isActive(), school.createdAt(), school.updatedAt());
    }
}
