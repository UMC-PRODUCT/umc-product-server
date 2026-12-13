package com.umc.product.feedback.application.port.in.query.dto;

import java.time.Instant;

public record UserFeedbackTemplateVisibilityInfo(Long templateId, boolean isActive, Instant publishAt) {
}
