package com.umc.product.recruiting.application.port.in.query;

import com.umc.product.recruiting.application.port.in.query.dto.RecruitingInterviewAvailabilityInfo;

/**
 * 면접 쪽이 지원서에서 면접 가능 시간을 읽는 모듈 사이 포트. 웹 API를 열지 않으며, 운영진 권한 검사는 부르는 쪽이 한다.
 */
public interface GetRecruitingApplicationInterviewAvailabilityUseCase {

    /**
     * 제출된 지원서의 SCHEDULE 답에 담긴 면접 가능 시각을 돌려준다.
     * 시각은 면접 칸(30분) 시작 시각이고 오름차순이다. SCHEDULE 답이 없으면 빈 목록이다.
     * 지원서가 없거나 아직 제출되지 않았으면(DRAFT·CANCELLED) 404 RECRUITING-0004(RECRUITING_APPLICATION_NOT_FOUND)를 던진다.
     */
    RecruitingInterviewAvailabilityInfo getByApplicationId(Long applicationId);
}
