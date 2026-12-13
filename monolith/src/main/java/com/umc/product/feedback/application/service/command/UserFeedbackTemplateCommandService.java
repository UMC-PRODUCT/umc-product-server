package com.umc.product.feedback.application.service.command;

import java.util.Comparator;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.authorization.domain.exception.AuthorizationDomainException;
import com.umc.product.authorization.domain.exception.AuthorizationErrorCode;
import com.umc.product.feedback.application.port.in.command.ChangeUserFeedbackTemplateVisibilityUseCase;
import com.umc.product.feedback.application.port.in.command.CreateUserFeedbackTemplateUseCase;
import com.umc.product.feedback.application.port.in.command.DeleteUserFeedbackTemplateUseCase;
import com.umc.product.feedback.application.port.in.command.dto.ChangeUserFeedbackTemplateVisibilityCommand;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand.Option;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand.Question;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand.Section;
import com.umc.product.feedback.application.port.in.command.dto.DeleteUserFeedbackTemplateCommand;
import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;
import com.umc.product.feedback.application.port.in.query.dto.UserFeedbackTemplateVisibilityInfo;
import com.umc.product.feedback.application.port.out.LoadUserFeedbackTemplatePort;
import com.umc.product.feedback.application.port.out.SaveUserFeedbackTemplatePort;
import com.umc.product.feedback.domain.UserFeedbackTemplate;
import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;
import com.umc.product.feedback.domain.exception.FeedbackDomainException;
import com.umc.product.feedback.domain.exception.FeedbackErrorCode;
import com.umc.product.form.application.port.in.command.ManageFormSectionUseCase;
import com.umc.product.form.application.port.in.command.ManageFormUseCase;
import com.umc.product.form.application.port.in.command.ManageQuestionOptionUseCase;
import com.umc.product.form.application.port.in.command.ManageQuestionUseCase;
import com.umc.product.form.application.port.in.command.dto.CreateDraftFormCommand;
import com.umc.product.form.application.port.in.command.dto.CreateFormSectionCommand;
import com.umc.product.form.application.port.in.command.dto.CreateQuestionCommand;
import com.umc.product.form.application.port.in.command.dto.CreateQuestionOptionCommand;
import com.umc.product.form.application.port.in.command.dto.DeleteFormCommand;
import com.umc.product.form.application.port.in.command.dto.PublishFormCommand;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class UserFeedbackTemplateCommandService implements CreateUserFeedbackTemplateUseCase,
    ChangeUserFeedbackTemplateVisibilityUseCase, DeleteUserFeedbackTemplateUseCase {

    private final CheckChallengerAuthorityUseCase checkChallengerAuthorityUseCase;
    private final LoadUserFeedbackTemplatePort loadUserFeedbackTemplatePort;
    private final SaveUserFeedbackTemplatePort saveUserFeedbackTemplatePort;
    private final ManageFormUseCase manageFormUseCase;
    private final ManageFormSectionUseCase manageFormSectionUseCase;
    private final ManageQuestionUseCase manageQuestionUseCase;
    private final ManageQuestionOptionUseCase manageQuestionOptionUseCase;
    private final GetFormResponseUseCase getFormResponseUseCase;

    @Override
    public AdminUserFeedbackTemplateInfo create(CreateUserFeedbackTemplateCommand command) {
        Long requesterMemberId = command.requesterMemberId();
        requireSuperAdmin(requesterMemberId);
        validateStructure(command);
        if (command.isActive()) {
            requireNoActiveTemplate(command.context(), command.targetType());
        }

        Long formId = manageFormUseCase.createDraft(CreateDraftFormCommand.builder()
            .createdMemberId(requesterMemberId)
            .title(command.title())
            .allowDuplicateResponses(false)
            .build());

        // Form에서 입력 순서대로 순번을 부여하므로 orderNo로 정렬한 뒤 생성
        for (Section section : command.sections().stream().sorted(Comparator.comparingLong(Section::orderNo)).toList()) {
            createSection(formId, requesterMemberId, section);
        }

        // 응답 가능 상태는 Form에서 관리하고 사용자 화면 노출은 피드백 템플릿에서 제어
        manageFormUseCase.publishForm(PublishFormCommand.builder()
            .formId(formId)
            .requesterMemberId(requesterMemberId)
            .build());

        UserFeedbackTemplate template = saveUserFeedbackTemplatePort.save(UserFeedbackTemplate.create(
            command.context(), command.targetType(), formId, command.description(), command.isActive(), command.publishAt()
        ));
        return new AdminUserFeedbackTemplateInfo(
            template.getId(),
            command.title(),
            template.getDescription(),
            template.getContext(),
            template.getTargetType(),
            template.isActive(),
            template.getPublishAt(),
            template.getCreatedAt()
        );
    }

    @Override
    public UserFeedbackTemplateVisibilityInfo changeVisibility(ChangeUserFeedbackTemplateVisibilityCommand command) {
        requireSuperAdmin(command.requesterMemberId());
        UserFeedbackTemplate template = loadUserFeedbackTemplatePort.getById(command.templateId());

        if (template.isActive() != command.isActive()) {
            if (command.isActive()) {
                requireNoActiveTemplate(template.getContext(), template.getTargetType());
            }
            template.changeVisibility(command.isActive());
            saveUserFeedbackTemplatePort.save(template);
        }

        return new UserFeedbackTemplateVisibilityInfo(template.getId(), template.isActive(), template.getPublishAt());
    }

    @Override
    public void delete(DeleteUserFeedbackTemplateCommand command) {
        requireSuperAdmin(command.requesterMemberId());
        UserFeedbackTemplate template = loadUserFeedbackTemplatePort.getById(command.templateId());
        Long formId = template.getFormId();

        // Form 삭제는 응답까지 제거하므로 응답이 있는 설문은 여기서 차단
        if (getFormResponseUseCase.existsByFormId(formId)) {
            throw new FeedbackDomainException(FeedbackErrorCode.USER_FEEDBACK_TEMPLATE_HAS_RESPONSES);
        }

        manageFormUseCase.deleteForm(DeleteFormCommand.builder()
            .formId(formId)
            .requesterMemberId(command.requesterMemberId())
            .build());

        saveUserFeedbackTemplatePort.deleteById(command.templateId());
    }

    private void requireSuperAdmin(Long requesterMemberId) {
        if (!checkChallengerAuthorityUseCase.isSuperAdmin(requesterMemberId)) {
            throw new AuthorizationDomainException(AuthorizationErrorCode.RESOURCE_ACCESS_DENIED);
        }
    }

    private void requireNoActiveTemplate(UserFeedbackContext context, UserFeedbackTargetType targetType) {
        if (loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType).isPresent()) {
            throw new FeedbackDomainException(FeedbackErrorCode.USER_FEEDBACK_TEMPLATE_ALREADY_ACTIVE);
        }
    }

    private void createSection(Long formId, Long requesterMemberId, Section section) {
        Long sectionId = manageFormSectionUseCase.createSection(CreateFormSectionCommand.builder()
            .formId(formId)
            .requesterMemberId(requesterMemberId)
            .title(section.title())
            .description(section.description())
            .build());
        for (Question question : section.questions().stream().sorted(Comparator.comparingLong(Question::orderNo)).toList()) {
            createQuestion(sectionId, requesterMemberId, question);
        }
    }

    private void createQuestion(Long sectionId, Long requesterMemberId, Question question) {
        Long questionId = manageQuestionUseCase.createQuestion(CreateQuestionCommand.builder()
            .sectionId(sectionId)
            .requesterMemberId(requesterMemberId)
            .type(question.type())
            .title(question.title())
            .description(question.description())
            .isRequired(question.isRequired())
            .build());
        for (Option option : question.options().stream().sorted(Comparator.comparingLong(Option::orderNo)).toList()) {
            manageQuestionOptionUseCase.createOption(CreateQuestionOptionCommand.builder()
                .questionId(questionId)
                .requesterMemberId(requesterMemberId)
                .content(option.content())
                .build());
        }
    }

    private void validateStructure(CreateUserFeedbackTemplateCommand command) {
        validateDistinctOrder(command.sections().stream().map(Section::orderNo), command.sections().size());
        for (Section section : command.sections()) {
            validateDistinctOrder(section.questions().stream().map(Question::orderNo), section.questions().size());
            for (Question question : section.questions()) {
                boolean validOptionCount = switch (question.type()) {
                    case SHORT_TEXT, LONG_TEXT -> question.options().isEmpty();
                    case RADIO, CHECKBOX -> question.options().size() >= 2;
                    default -> false;
                };
                if (!validOptionCount) {
                    throw new FeedbackDomainException(FeedbackErrorCode.INVALID_USER_FEEDBACK_FORM_STRUCTURE);
                }
                validateDistinctOrder(question.options().stream().map(Option::orderNo), question.options().size());
            }
        }
    }

    private void validateDistinctOrder(Stream<Long> orderNumbers, int size) {
        if (orderNumbers.distinct().count() != size) {
            throw new FeedbackDomainException(FeedbackErrorCode.INVALID_USER_FEEDBACK_FORM_STRUCTURE);
        }
    }
}
