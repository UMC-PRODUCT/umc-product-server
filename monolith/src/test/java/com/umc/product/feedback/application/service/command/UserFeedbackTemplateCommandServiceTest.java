package com.umc.product.feedback.application.service.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.umc.product.authorization.application.port.in.query.CheckChallengerAuthorityUseCase;
import com.umc.product.feedback.application.port.in.command.dto.ChangeUserFeedbackTemplateVisibilityCommand;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand.Question;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand.Section;
import com.umc.product.feedback.application.port.in.command.dto.DeleteUserFeedbackTemplateCommand;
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
import com.umc.product.form.application.port.in.command.dto.DeleteFormCommand;
import com.umc.product.form.application.port.in.query.GetFormResponseUseCase;
import com.umc.product.form.domain.enums.QuestionType;

@ExtendWith(MockitoExtension.class)
class UserFeedbackTemplateCommandServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long TEMPLATE_ID = 101L;
    private static final Long FORM_ID = 201L;

    @Mock
    CheckChallengerAuthorityUseCase checkChallengerAuthorityUseCase;
    @Mock
    LoadUserFeedbackTemplatePort loadUserFeedbackTemplatePort;
    @Mock
    SaveUserFeedbackTemplatePort saveUserFeedbackTemplatePort;
    @Mock
    ManageFormUseCase manageFormUseCase;
    @Mock
    ManageFormSectionUseCase manageFormSectionUseCase;
    @Mock
    ManageQuestionUseCase manageQuestionUseCase;
    @Mock
    ManageQuestionOptionUseCase manageQuestionOptionUseCase;
    @Mock
    GetFormResponseUseCase getFormResponseUseCase;

    @InjectMocks
    UserFeedbackTemplateCommandService sut;

    @Test
    @DisplayName("이미 활성 설문이 있는 조합에는 새 폼을 생성하지 않는다")
    void 활성_설문이_있으면_새_폼을_생성하지_않는다() {
        // Given
        UserFeedbackContext context = UserFeedbackContext.MATCHING_COMPLETED;
        UserFeedbackTargetType targetType = UserFeedbackTargetType.ALL;
        given(checkChallengerAuthorityUseCase.isSuperAdmin(MEMBER_ID)).willReturn(true);
        given(loadUserFeedbackTemplatePort.findByContextAndTargetType(context, targetType))
            .willReturn(Optional.of(UserFeedbackTemplate.create(context, targetType, FORM_ID)));
        Question question = new Question(QuestionType.SHORT_TEXT, "의견", null, true, 1L, List.of());
        Section section = new Section("사용자 조사", null, 1L, List.of(question));
        CreateUserFeedbackTemplateCommand command = new CreateUserFeedbackTemplateCommand(
            MEMBER_ID, context, targetType, "만족도 조사", null, true, null, List.of(section)
        );

        // When / Then
        assertThatThrownBy(() -> sut.create(command))
            .isInstanceOfSatisfying(FeedbackDomainException.class,
                exception -> assertThat(exception.getBaseCode())
                    .isEqualTo(FeedbackErrorCode.USER_FEEDBACK_TEMPLATE_ALREADY_ACTIVE));
        then(manageFormUseCase).shouldHaveNoInteractions();
        then(saveUserFeedbackTemplatePort).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("비활성 설문을 활성화할 때 등록한 공개 시작 시각을 유지한다")
    void 활성화해도_공개_시작_시각을_유지한다() {
        // Given
        Instant publishAt = Instant.parse("2026-12-15T00:00:00Z");
        given(checkChallengerAuthorityUseCase.isSuperAdmin(MEMBER_ID)).willReturn(true);
        UserFeedbackTemplate template = UserFeedbackTemplate.create(
            UserFeedbackContext.MATCHING_COMPLETED, UserFeedbackTargetType.ALL, FORM_ID, null, false, publishAt
        );
        given(loadUserFeedbackTemplatePort.getById(TEMPLATE_ID)).willReturn(template);

        // When
        UserFeedbackTemplateVisibilityInfo result = sut.changeVisibility(
            new ChangeUserFeedbackTemplateVisibilityCommand(MEMBER_ID, TEMPLATE_ID, true)
        );

        // Then
        assertThat(result.isActive()).isTrue();
        assertThat(result.publishAt()).isEqualTo(publishAt);
        then(saveUserFeedbackTemplatePort).should().save(template);
        then(manageFormUseCase).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("응답이 없으면 템플릿과 연결된 폼을 삭제한다")
    void 응답이_없으면_템플릿과_폼을_삭제한다() {
        // Given
        givenSuperAdminAndTemplate();
        given(getFormResponseUseCase.existsByFormId(FORM_ID)).willReturn(false);

        // When
        sut.delete(new DeleteUserFeedbackTemplateCommand(MEMBER_ID, TEMPLATE_ID));

        // Then
        InOrder deletionOrder = inOrder(manageFormUseCase, saveUserFeedbackTemplatePort);
        then(manageFormUseCase).should(deletionOrder).deleteForm(DeleteFormCommand.builder()
            .formId(FORM_ID)
            .requesterMemberId(MEMBER_ID)
            .build());
        then(saveUserFeedbackTemplatePort).should(deletionOrder).deleteById(TEMPLATE_ID);
    }

    @Test
    @DisplayName("응답이 있으면 템플릿과 폼을 삭제하지 않고 충돌 오류를 반환한다")
    void 응답이_있으면_삭제를_거절한다() {
        // Given
        givenSuperAdminAndTemplate();
        given(getFormResponseUseCase.existsByFormId(FORM_ID)).willReturn(true);

        // When / Then
        assertThatThrownBy(() -> sut.delete(new DeleteUserFeedbackTemplateCommand(MEMBER_ID, TEMPLATE_ID)))
            .isInstanceOfSatisfying(FeedbackDomainException.class,
                exception -> assertThat(exception.getBaseCode())
                    .isEqualTo(FeedbackErrorCode.USER_FEEDBACK_TEMPLATE_HAS_RESPONSES));
        then(saveUserFeedbackTemplatePort).shouldHaveNoInteractions();
        then(manageFormUseCase).shouldHaveNoInteractions();
    }

    private void givenSuperAdminAndTemplate() {
        given(checkChallengerAuthorityUseCase.isSuperAdmin(MEMBER_ID)).willReturn(true);
        given(loadUserFeedbackTemplatePort.getById(TEMPLATE_ID)).willReturn(UserFeedbackTemplate.create(
            UserFeedbackContext.MATCHING_COMPLETED, UserFeedbackTargetType.ALL, FORM_ID
        ));
    }
}
