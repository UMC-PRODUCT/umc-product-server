package com.umc.product.feedback.application.port.in.command;

import com.umc.product.feedback.application.port.in.command.dto.DeleteUserFeedbackTemplateCommand;

public interface DeleteUserFeedbackTemplateUseCase {

    void delete(DeleteUserFeedbackTemplateCommand command);
}
