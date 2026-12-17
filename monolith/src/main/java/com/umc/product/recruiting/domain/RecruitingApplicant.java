package com.umc.product.recruiting.domain;

/**
 * 지원하는 회원. 지원서 이름은 회원 이름에서 공백 문자를 모두 지운 값이고, 이메일은 회원 계정 이메일을 정규화한 값이다.
 */
public record RecruitingApplicant(
    Long memberId,
    Long schoolId,
    String name,
    RecruitingApplicantEmail email
) {

    public static RecruitingApplicant of(Long memberId, Long schoolId, String memberName, String memberEmail) {
        return new RecruitingApplicant(
            memberId,
            schoolId,
            removeWhitespace(memberName),
            RecruitingApplicantEmail.from(memberEmail)
        );
    }

    public String normalizedEmail() {
        return email.value();
    }

    /**
     * 회원 이름에는 공백이 있을 수 있지만 지원자 이름에는 공백을 쓸 수 없어 앞뒤·가운데 공백 문자를 모두 지운다.
     */
    private static String removeWhitespace(String memberName) {
        if (memberName == null) {
            return null;
        }
        return memberName.codePoints()
            .filter(codePoint -> !Character.isWhitespace(codePoint))
            .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
            .toString();
    }
}
