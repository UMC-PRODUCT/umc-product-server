package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingOpenNoticeV2Info;

public interface GetRecruitingNoticeV2UseCase {

    /**
     * 로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 지금 서류를 접수하는 공고를 찾습니다.
     */
    RecruitingOpenNoticeV2Info getOpenNotice(Long memberId);
}
