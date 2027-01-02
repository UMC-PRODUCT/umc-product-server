package com.umc.product.member.application.port.in.query.dto;

public record PasswordResetAccountInfo(Long memberId, boolean hasCredential) {
}
