package com.umc.product.recruiting.application.service.query;

import java.util.List;

import org.springframework.stereotype.Component;

import com.umc.product.recruiting.application.port.out.LoadRecruitingApplicationPort;
import com.umc.product.recruiting.domain.RecruitingApplication;
import com.umc.product.recruiting.domain.exception.RecruitingDomainException;
import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 지원자 본인에게 보이는 지원서를 읽는 한 곳. 내 지원서 목록·상세·답변이 같이 쓴다.
 * 작성 중·철회 지원서는 여기서 거르므로 뒤에서 결과를 계산해도 RECRUITING-0300이 나지 않는다.
 */
@Component
@RequiredArgsConstructor
public class RecruitingMyApplicationReader {

    private final LoadRecruitingApplicationPort loadApplicationPort;

    public List<RecruitingApplication> listShown(Long memberId) {
        return loadApplicationPort.listByApplicantMemberId(memberId).stream()
            .filter(application -> application.isShownToApplicant(memberId))
            .sorted(RecruitingApplication.NEWEST_SUBMITTED_FIRST)
            .toList();
    }

    /**
     * 없는 지원서와 보이지 않는 지원서를 나누지 않고 같은 404로 응답한다. 남의 지원서가 있는지 드러내지 않는다.
     */
    public RecruitingApplication getShown(Long memberId, Long applicationId) {
        return loadApplicationPort.findByIdWithDetails(applicationId)
            .filter(application -> application.isShownToApplicant(memberId))
            .orElseThrow(() -> new RecruitingDomainException(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_FOUND));
    }
}
