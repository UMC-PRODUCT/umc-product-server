package com.umc.product.feedback.application.service.query;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.feedback.application.port.in.query.ListAdminUserFeedbackTemplatesUseCase;
import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;
import com.umc.product.feedback.application.port.out.LoadUserFeedbackTemplatePort;
import com.umc.product.feedback.domain.UserFeedbackTemplate;
import com.umc.product.form.application.port.in.query.GetFormUseCase;
import com.umc.product.form.application.port.in.query.dto.FormWithStructureInfo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminUserFeedbackTemplateQueryService implements ListAdminUserFeedbackTemplatesUseCase {

    private final CheckChallengerAuthorityUseCase checkChallengerAuthorityUseCase;
    private final LoadUserFeedbackTemplatePort loadUserFeedbackTemplatePort;
    private final GetFormUseCase getFormUseCase;

    @Override
    public List<AdminUserFeedbackTemplateInfo> listTemplates(Long requesterMemberId) {
        if (!checkChallengerAuthorityUseCase.isSuperAdmin(requesterMemberId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }

        List<UserFeedbackTemplate> templates = loadUserFeedbackTemplatePort.listAllOrderByCreatedAtDesc();
        List<Long> formIds = templates.stream().map(UserFeedbackTemplate::getFormId).toList();
        Map<Long, FormWithStructureInfo> forms = getFormUseCase.batchGetFormsWithStructure(formIds);

        return templates.stream()
            .map(template -> new AdminUserFeedbackTemplateInfo(
                template.getId(),
                forms.get(template.getFormId()).title(),
                template.getDescription(),
                template.getContext(),
                template.getTargetType(),
                template.isActive(),
                template.getPublishAt(),
                template.getCreatedAt()
            ))
            .toList();
    }
}
