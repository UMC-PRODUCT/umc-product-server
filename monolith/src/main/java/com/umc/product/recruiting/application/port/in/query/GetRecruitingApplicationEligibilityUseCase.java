package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationEligibilityInfo;

public interface GetRecruitingApplicationEligibilityUseCase {

    /**
     * 로그인한 회원이 공고(회차)에 지금 지원할 수 있는지와 지원할 수 없는 사유를 모두 찾습니다.
     * 탭에 보이지 않는 공고는 RECRUITING-0002(404)입니다. 다른 학교 공고는 404가 아니라 NOT_MY_SCHOOL 사유입니다.
     */
    RecruitingApplicationEligibilityInfo getEligibility(Long memberId, Long noticeId);
}
