package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingPublicNoticesV2Info;
import com.umc.product.recruiting.domain.RecruitingNoticeStatus;

public interface ListPublicRecruitingNoticesV2UseCase {

    /**
     * 로그인하지 않은 사람에게 오늘 날짜 기수의 전체 학교 공고를 한 페이지 보여 줍니다. 공고마다 보이는 규칙은 로그인 탭과 같습니다.
     * 페이지는 1부터이고, 범위를 넘으면 가장 가까운 페이지(1 또는 마지막)를 돌려줍니다.
     */
    RecruitingPublicNoticesV2Info listPublicNotices(RecruitingNoticeStatus status, int page);
}
