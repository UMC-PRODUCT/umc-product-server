package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingClosedNoticesV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingNoticeV2Info;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingOpenNoticeV2Info;

public interface GetRecruitingNoticeV2UseCase {

    /**
     * 로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 지금 서류를 접수하는 공고를 찾습니다.
     */
    RecruitingOpenNoticeV2Info getOpenNotice(Long memberId);

    /**
     * 로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 마감된 공고를 정규 모집 → 추가 모집 차수 순으로 찾습니다.
     */
    RecruitingClosedNoticesV2Info getClosedNotices(Long memberId);

    /**
     * 로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 본문을 찾습니다. 진행 중·마감 탭에 보이는 공고만 볼 수 있고
     * (진행 중은 getOpenNotice가 고르는 공고뿐), 그 밖의 공고는 RECRUITING-0002(404)입니다.
     */
    RecruitingNoticeV2Info getNotice(Long memberId, Long noticeId);
}
