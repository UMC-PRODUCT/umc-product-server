package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSubmittedAnswersV2Info;

public interface GetMyRecruitingApplicationAnswersV2UseCase {

    /**
     * 내 지원서에 제출한 답변을 지원한 파트의 양식 섹션 모양으로 찾습니다.
     * 지원서를 찾지 못하거나 연결된 form 응답이 이 지원서 것이 아니면 RECRUITING-0004(404)입니다.
     */
    RecruitingSubmittedAnswersV2Info getMyApplicationAnswers(Long memberId, Long applicationId);
}
