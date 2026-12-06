package com.umc.product.recruiting.domain.enums;

public enum RecruitingApplicationStatus {
    DRAFT,
    SUBMITTED,
    DOCUMENT_FAILED,
    INTERVIEW_ASSIGNED,
    INTERVIEW_SKIPPED,
    FINAL_PASSED,
    FINAL_FAILED,
    CANCELLED;

    /**
     * 이 상태의 지원서가 같은 기수의 다른 지원을 막는지 본다. 작성 중·진행 중·합격 상태만 막는다.
     */
    public boolean blocksReapplication() {
        return switch (this) {
            case DRAFT, SUBMITTED, INTERVIEW_ASSIGNED, INTERVIEW_SKIPPED, FINAL_PASSED -> true;
            case DOCUMENT_FAILED, FINAL_FAILED, CANCELLED -> false;
        };
    }
}
