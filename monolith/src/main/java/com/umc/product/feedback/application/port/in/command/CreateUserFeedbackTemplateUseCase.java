package com.umc.product.feedback.application.port.in.command;

import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand;
import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;

public interface CreateUserFeedbackTemplateUseCase {

    AdminUserFeedbackTemplateInfo create(CreateUserFeedbackTemplateCommand command);
}
