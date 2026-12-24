package com.umc.product.test.application.port.in.command.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.common.domain.enums.ChallengerTrack;

/**
 * 리크루팅 제출 부하 테스트 시드 결과. noticeId는 회차(round) ID다.
 */
public record SeedRecruitingSubmitResult(
    Long gisuId,
    Long schoolId,
    Long seasonId,
    Long noticeId,
    Long staffMemberId,
    List<Long> memberIds,
    Instant documentStartAt,
    Instant deadline,
    ChallengerTrack track,
    Questions questions
) {

    /**
     * 지원자 화면(V2 지원서 양식 조회)에서 읽은 문항·선택지 ID.
     */
    public record Questions(
        Long shortTextQuestionId,
        Long singleChoiceQuestionId,
        List<Long> singleChoiceOptionIds,
        Long checkboxQuestionId,
        List<Long> checkboxOptionIds,
        Long trackQuestionId
    ) {
    }
}
