package com.umc.product.recruiting.application.port.out;

import java.util.Map;

import com.umc.product.common.domain.enums.ChallengerTrack;

public interface LoadRecruitingApplicantCountV2Port {

    /**
     * gisuId에 속한 지원서 중 DRAFT·CANCELLED를 제외한 것을 학교별·트랙별로 집계합니다.
     *
     * @return Map&lt;schoolId, Map&lt;ChallengerTrack, count&gt;&gt;
     */
    Map<Long, Map<ChallengerTrack, Long>> countSubmittedGroupBySchoolAndFirstChoice(Long gisuId);
}
