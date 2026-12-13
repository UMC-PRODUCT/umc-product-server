package com.umc.product.feedback.adapter.in.web.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.umc.product.feedback.application.port.in.command.dto.ChangeUserFeedbackTemplateVisibilityCommand;

import jakarta.validation.constraints.NotNull;

public record ChangeUserFeedbackTemplateVisibilityRequest(@JsonProperty("isActive") @NotNull Boolean isActive) {

    public ChangeUserFeedbackTemplateVisibilityCommand toCommand(Long requesterMemberId, Long templateId) {
        return new ChangeUserFeedbackTemplateVisibilityCommand(requesterMemberId, templateId, isActive);
    }
}
