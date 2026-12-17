package com.umc.product.recruiting.domain.enums;

/**
 * 지원자에게 보이는 지원서 상태. 지원자는 작성 중(DRAFT)·철회(CANCELLED)를 보지 않고 제출했는지만 본다.
 */
public enum RecruitingApplicationState {
    NONE,
    SUBMITTED;

    public static RecruitingApplicationState from(RecruitingApplicationStatus status) {
        return switch (status) {
            case DRAFT, CANCELLED -> NONE;
            case SUBMITTED, DOCUMENT_FAILED, INTERVIEW_ASSIGNED, INTERVIEW_SKIPPED, FINAL_PASSED, FINAL_FAILED ->
                SUBMITTED;
        };
    }
}
