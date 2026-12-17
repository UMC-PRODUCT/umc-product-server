package com.umc.product.recruiting.application.port.in.query;

import java.util.List;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingMyApplicationV2Info;

public interface ListMyRecruitingApplicationsV2UseCase {

    /**
     * 로그인한 회원이 제출한 지원서를 기수·학교와 상관없이 제출 최신순으로 찾습니다. 작성 중·철회 지원서는 뺍니다.
     */
    List<RecruitingMyApplicationV2Info> listMyApplications(Long memberId);
}
