package com.umc.product.feedback.application.port.in.query;

import java.util.List;

import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;

public interface ListAdminUserFeedbackTemplatesUseCase {

    List<AdminUserFeedbackTemplateInfo> listTemplates(Long requesterMemberId);
}
