package com.umc.product.recruiting.domain.enums;

import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 지원할 수 없는 사유. 선언 순서가 판정 순서이고, 제출은 첫 사유의 오류 코드로 거절한다.
 */
@Getter
@RequiredArgsConstructor
public enum RecruitingIneligibleReason {
    NOT_MY_SCHOOL(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_MY_SCHOOL),
    APPLICATION_CLOSED(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED),
    ALREADY_APPLIED(RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS),
    ACTIVE_IN_OTHER_SCHOOL(RecruitingErrorCode.RECRUITING_APPLICATION_DIFFERENT_SCHOOL_EXISTS),
    ACTIVE_IN_GISU(RecruitingErrorCode.RECRUITING_APPLICATION_REAPPLICATION_BLOCKED);

    private final RecruitingErrorCode errorCode;
}
