package com.umc.product.organization.adapter.out.persistence.chapter;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.umc.product.organization.domain.ChapterSchool;

public interface ChapterSchoolJpaRepository extends JpaRepository<ChapterSchool, Long> {

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM ChapterSchool cs WHERE cs.school.id IN :schoolIds")
    void deleteAllBySchoolIdIn(@Param("schoolIds") List<Long> schoolIds);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM ChapterSchool cs WHERE cs.chapter.id = :chapterId")
    void deleteAllByChapterId(@Param("chapterId") Long chapterId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ChapterSchool cs WHERE cs.chapter.id IN (SELECT c.id FROM Chapter c WHERE c.gisu.id = :gisuId)")
    void deleteAllByGisuId(@Param("gisuId") Long gisuId);

    @Query("SELECT cs FROM ChapterSchool cs " +
        "JOIN FETCH cs.chapter " +
        "JOIN FETCH cs.school " +
        "WHERE cs.chapter.gisu.id = :gisuId")
    List<ChapterSchool> findByGisuIdWithChapterAndSchool(@Param("gisuId") Long gisuId);
}
