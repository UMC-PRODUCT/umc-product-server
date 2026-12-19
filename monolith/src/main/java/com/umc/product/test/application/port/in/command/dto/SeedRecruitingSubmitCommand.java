package com.umc.product.test.application.port.in.command.dto;

/**
 * 리크루팅 제출 부하 테스트 시드 입력.
 *
 * @param memberCount         공고 학교에 만들 지원자 회원 수
 * @param deadlineSeconds     시드가 끝나는 시각부터 서류 마감까지 남길 초
 * @param openedSecondsBefore 서류 접수를 시드 시각보다 몇 초 전에 시작한 것으로 둘지
 */
public record SeedRecruitingSubmitCommand(
    int memberCount,
    long deadlineSeconds,
    long openedSecondsBefore
) {

    public static SeedRecruitingSubmitCommand of(int memberCount, long deadlineSeconds, long openedSecondsBefore) {
        return new SeedRecruitingSubmitCommand(memberCount, deadlineSeconds, openedSecondsBefore);
    }
}
