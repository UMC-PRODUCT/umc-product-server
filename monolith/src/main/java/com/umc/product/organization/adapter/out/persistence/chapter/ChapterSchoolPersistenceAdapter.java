package com.umc.product.organization.adapter.out.persistence.chapter;


import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.umc.product.organization.application.port.out.command.SaveChapterSchoolPort;
import com.umc.product.organization.application.port.out.query.LoadChapterSchoolPort;
import com.umc.product.organization.domain.ChapterSchool;
import com.umc.product.organization.exception.OrganizationDomainException;
import com.umc.product.organization.exception.OrganizationErrorCode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ChapterSchoolPersistenceAdapter implements LoadChapterSchoolPort, SaveChapterSchoolPort {

    private final ChapterSchoolJpaRepository chapterSchoolJpaRepository;
    private final ChapterSchoolQueryRepository chapterSchoolQueryRepository;

    @Override
    public List<ChapterSchool> findByGisuId(Long gisuId) {
        return chapterSchoolJpaRepository.findByGisuIdWithChapterAndSchool(gisuId);
    }

    @Override
    public List<ChapterSchool> findByGisuIds(Set<Long> gisuIds) {
        return chapterSchoolQueryRepository.findByGisuIdIn(gisuIds);
    }

    @Override
    public ChapterSchool save(ChapterSchool chapterSchool) {
        return chapterSchoolJpaRepository.save(chapterSchool);
    }

    @Override
    public void deleteAllBySchoolIds(List<Long> schoolIds) {
        chapterSchoolJpaRepository.deleteAllBySchoolIdIn(schoolIds);
    }

    @Override
    public void deleteAllByChapterId(Long chapterId) {
        chapterSchoolJpaRepository.deleteAllByChapterId(chapterId);
    }

    @Override
    public void deleteAllByGisuId(Long gisuId) {
        chapterSchoolJpaRepository.deleteAllByGisuId(gisuId);
    }

    @Override
    public ChapterSchool findByChapterIdAndSchoolId(Long chapterId, Long schoolId) {
        return chapterSchoolQueryRepository
            .findByChapterIdAndSchoolId(chapterId, schoolId)
            .orElseThrow(() -> new OrganizationDomainException(OrganizationErrorCode.NO_SUCH_CHAPTER_SCHOOL));
    }

    @Override
    public List<ChapterSchool> findBySchoolId(Long schoolId) {
        return chapterSchoolQueryRepository.findBySchoolId(schoolId);
    }

    @Override
    public List<ChapterSchool> findBySchoolIds(Collection<Long> schoolIds) {
        return chapterSchoolQueryRepository.findBySchoolIdIn(schoolIds);
    }

    @Override
    public List<ChapterSchool> findByGisuIdsAndSchoolIds(Set<Long> gisuIds, Set<Long> schoolIds) {
        return chapterSchoolQueryRepository.findByGisuIdInAndSchoolIdIn(gisuIds, schoolIds);
    }

}
