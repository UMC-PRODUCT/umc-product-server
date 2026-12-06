package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingApplicationFormV2Info;

public interface GetRecruitingApplicationFormV2UseCase {

    /**
     * 로그인한 회원이 지금 지원할 수 있는 내 학교 공고의 지원서 양식(섹션·문항·면접 가능 시간 칸)을 찾습니다.
     * 탭에 보이지 않는 공고와 다른 학교 공고는 RECRUITING-0002(404), 마감된 공고는 RECRUITING-0332(409)입니다.
     */
    RecruitingApplicationFormV2Info getApplicationForm(Long memberId, Long noticeId);
}
