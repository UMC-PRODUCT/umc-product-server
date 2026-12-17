package com.umc.product.feedback.application.port.in.query.dto;

import java.time.Instant;

import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;

public record AdminUserFeedbackTemplateInfo(
    Long templateId,
    String title,
    String description,
    UserFeedbackContext context,
    UserFeedbackTargetType targetType,
    boolean isActive,
    Instant publishAt,
    Instant createdAt
) {
}
