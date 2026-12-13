package com.umc.product.feedback.application.port.in.command.dto;

public record ChangeUserFeedbackTemplateVisibilityCommand(Long requesterMemberId, Long templateId, boolean isActive) {
}
