package com.umc.product.recruiting.adapter.out.persistence;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

public interface RecruitingApplicantCountV2JpaRepository extends JpaRepository<RecruitingApplication, Long> {

    @Query("""
        SELECT a.round.season.schoolId, a.applicantProfile.firstChoice, COUNT(a)
        FROM RecruitingApplication a
        WHERE a.round.season.gisuId = :gisuId
        AND a.status NOT IN :excludedStatuses
        GROUP BY a.round.season.schoolId, a.applicantProfile.firstChoice
        """)
    List<Object[]> countGroupBySchoolAndTrack(
        @Param("gisuId") Long gisuId,
        @Param("excludedStatuses") Collection<RecruitingApplicationStatus> excludedStatuses
    );
}
