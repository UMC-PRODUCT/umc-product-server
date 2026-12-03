package com.umc.product.curriculum.adapter.out.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.umc.product.curriculum.domain.WeeklyCurriculum;

public interface WeeklyCurriculumJpaRepository extends JpaRepository<WeeklyCurriculum, Long> {

    boolean existsByCurriculumId(Long curriculumId);

    List<WeeklyCurriculum> findByCurriculumIdInOrderByWeekNoAscIsExtraAsc(List<Long> curriculumIds);

    List<WeeklyCurriculum> findByCurriculumIdOrderByWeekNoAscIsExtraAsc(Long curriculumId);

    List<WeeklyCurriculum> findByCurriculumIdAndWeekNoOrderByIsExtraAsc(Long curriculumId, Long weekNo);

    boolean existsByCurriculumIdAndWeekNoAndIsExtra(Long curriculumId, Long weekNo, boolean isExtra);

    boolean existsByCurriculumIdAndWeekNoAndIsExtraAndIdNot(Long curriculumId, Long weekNo, boolean isExtra, Long id);
}
