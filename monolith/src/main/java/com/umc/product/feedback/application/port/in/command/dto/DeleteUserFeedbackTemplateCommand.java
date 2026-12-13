package com.umc.product.feedback.application.port.in.command.dto;

public record DeleteUserFeedbackTemplateCommand(Long requesterMemberId, Long templateId) {
}
