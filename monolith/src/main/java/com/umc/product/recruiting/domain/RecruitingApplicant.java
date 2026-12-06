package com.umc.product.recruiting.domain;

/**
 * 지원하는 회원. 지원서 이메일은 회원 계정 이메일을 정규화한 값이다.
 */
public record RecruitingApplicant(
    Long memberId,
    Long schoolId,
    RecruitingApplicantEmail email
) {

    public static RecruitingApplicant of(Long memberId, Long schoolId, String memberEmail) {
        return new RecruitingApplicant(memberId, schoolId, RecruitingApplicantEmail.from(memberEmail));
    }

    public String normalizedEmail() {
        return email.value();
    }
}
