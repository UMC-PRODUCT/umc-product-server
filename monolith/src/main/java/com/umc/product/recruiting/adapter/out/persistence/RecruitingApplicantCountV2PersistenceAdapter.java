package com.umc.product.recruiting.adapter.out.persistence;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.umc.product.common.domain.enums.ChallengerTrack;
import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicantCountV2Port;
import com.umc.product.recruiting.domain.enums.RecruitingApplicationStatus;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RecruitingApplicantCountV2PersistenceAdapter implements LoadRecruitingApplicantCountV2Port {

    private static final EnumSet<RecruitingApplicationStatus> EXCLUDED_STATUSES =
        EnumSet.of(RecruitingApplicationStatus.DRAFT, RecruitingApplicationStatus.CANCELLED);

    private final RecruitingApplicantCountV2JpaRepository repository;

    @Override
    public Map<Long, Map<ChallengerTrack, Long>> countSubmittedGroupBySchoolAndFirstChoice(Long gisuId) {
        List<Object[]> rows = repository.countGroupBySchoolAndTrack(gisuId, EXCLUDED_STATUSES);
        Map<Long, Map<ChallengerTrack, Long>> result = new HashMap<>();
        for (Object[] row : rows) {
            Long schoolId = (Long) row[0];
            ChallengerTrack track = (ChallengerTrack) row[1];
            Long count = (Long) row[2];
            result.computeIfAbsent(schoolId, k -> new HashMap<>()).put(track, count);
        }
        return result;
    }
}
