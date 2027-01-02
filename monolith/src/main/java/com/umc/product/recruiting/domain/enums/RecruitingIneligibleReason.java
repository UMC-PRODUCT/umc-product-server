package com.umc.product.recruiting.domain.enums;

import com.umc.product.recruiting.domain.exception.RecruitingErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 지원할 수 없는 사유. 선언 순서가 판정 순서이고, 제출은 첫 사유의 오류 코드로 거절한다.
 * <p>
 * 이미 지원을 마감보다 앞에 둔다. 저장된 지원자가 응답을 못 받고 마감 뒤 다시 내면 "마감"이 아니라 "이미 지원"을 받아야 한다.
 */
@Getter
@RequiredArgsConstructor
public enum RecruitingIneligibleReason {
    NOT_MY_SCHOOL(RecruitingErrorCode.RECRUITING_APPLICATION_NOT_MY_SCHOOL),
    ALREADY_APPLIED(RecruitingErrorCode.RECRUITING_APPLICATION_ALREADY_EXISTS),
    APPLICATION_CLOSED(RecruitingErrorCode.RECRUITING_APPLICATION_NOTICE_CLOSED),
    ACTIVE_IN_OTHER_SCHOOL(RecruitingErrorCode.RECRUITING_APPLICATION_DIFFERENT_SCHOOL_EXISTS),
    ACTIVE_IN_GISU(RecruitingErrorCode.RECRUITING_APPLICATION_REAPPLICATION_BLOCKED);

    private final RecruitingErrorCode errorCode;
}
