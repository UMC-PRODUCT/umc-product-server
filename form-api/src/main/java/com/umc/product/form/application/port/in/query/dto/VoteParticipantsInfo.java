package com.umc.product.form.application.port.in.query.dto;

import java.util.List;

public record VoteParticipantsInfo(boolean isAnonymous, List<OptionInfo> options) {

    public record OptionInfo(Long optionId, String content, List<Long> selectedMemberIds) {
    }
}
