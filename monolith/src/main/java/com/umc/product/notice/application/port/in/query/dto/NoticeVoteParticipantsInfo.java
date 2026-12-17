package com.umc.product.notice.application.port.in.query.dto;

import java.util.List;

import com.umc.product.member.application.port.in.query.dto.MemberDisplayProfileInfo;

public record NoticeVoteParticipantsInfo(List<OptionInfo> options) {
    public record OptionInfo(Long optionId, String content, List<MemberDisplayProfileInfo> participants) {
    }
}
