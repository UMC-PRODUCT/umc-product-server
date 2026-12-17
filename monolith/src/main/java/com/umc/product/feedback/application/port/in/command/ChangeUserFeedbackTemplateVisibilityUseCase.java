package com.umc.product.feedback.application.port.in.command;

import com.umc.product.feedback.application.port.in.command.dto.ChangeUserFeedbackTemplateVisibilityCommand;
import com.umc.product.feedback.application.port.in.query.dto.UserFeedbackTemplateVisibilityInfo;

public interface ChangeUserFeedbackTemplateVisibilityUseCase {

    UserFeedbackTemplateVisibilityInfo changeVisibility(ChangeUserFeedbackTemplateVisibilityCommand command);
}
