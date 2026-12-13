package com.umc.product.feedback.application.port.in.command.dto;

import java.time.Instant;
import java.util.List;

import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;
import com.umc.product.form.domain.enums.QuestionType;

public record CreateUserFeedbackTemplateCommand(
    Long requesterMemberId,
    UserFeedbackContext context,
    UserFeedbackTargetType targetType,
    String title,
    String description,
    boolean isActive,
    Instant publishAt,
    List<Section> sections
) {

    public record Section(String title, String description, long orderNo, List<Question> questions) {
    }

    public record Question(QuestionType type, String title, String description, boolean isRequired, long orderNo, List<Option> options) {
    }

    public record Option(String content, long orderNo) {
    }
}
