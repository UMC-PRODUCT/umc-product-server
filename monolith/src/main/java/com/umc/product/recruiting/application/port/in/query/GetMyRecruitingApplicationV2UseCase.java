package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingAppliedNoticeV2Info;

public interface GetMyRecruitingApplicationV2UseCase {

    /**
     * 내 지원서 하나와 지원한 공고 본문을 찾습니다. 공고가 지금 탭에 보이지 않아도 찾습니다.
     * 없는·남의·작성 중·철회·지워진 회차의 지원서는 모두 RECRUITING-0004(404)입니다.
     */
    RecruitingAppliedNoticeV2Info getMyApplication(Long memberId, Long applicationId);
}
