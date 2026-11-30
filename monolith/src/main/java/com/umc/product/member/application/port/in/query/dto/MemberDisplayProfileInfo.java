package com.umc.product.member.application.port.in.query.dto;

public record MemberDisplayProfileInfo(
    Long memberId,
    String name,
    String nickname,
    String profileImageUrl,
    String organizationName
) {
}
