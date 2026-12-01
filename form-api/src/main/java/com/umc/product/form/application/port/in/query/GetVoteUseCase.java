package com.umc.product.form.application.port.in.query;

import com.umc.product.form.application.port.in.command.ManageFormResponseUseCase;
import com.umc.product.form.application.port.in.query.dto.VoteInfo;
import com.umc.product.form.application.port.in.query.dto.VoteParticipantsInfo;

/**
 * 설문 도메인의 투표 정보를 조회하기 위한 유스케이스
 */
public interface GetVoteUseCase {

    /**
     * 특정 폼(투표)의 상세 결과 및 사용자의 선택 내역을 조회합니다.
     *
     * @param formId   조회할 폼 ID
     * @param memberId 조회하는 회원 ID (본인의 선택 내역 확인용)
     * @return 투표 상세 정보 DTO
     */
    VoteInfo getVoteInfo(Long formId, Long memberId);

    /**
     * 선택지를 지정하면 해당 선택지의 참여자만 조회합니다. 익명 투표는 선택지와 참여자를 반환하지 않습니다.
     */
    VoteParticipantsInfo getVoteParticipants(Long formId, Long optionId);

    /**
     * 투표(1섹션 1질문 전제)의 유일한 질문 ID를 반환합니다.
     * 소비자 도메인이 {@link ManageFormResponseUseCase}를
     * 직접 호출할 때 필요한 questionId를 제공.
     */
    Long getPrimaryQuestionId(Long voteId);
}
