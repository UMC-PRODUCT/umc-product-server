package com.umc.product.feedback.adapter.in.web.dto.request;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.umc.product.feedback.application.port.in.command.dto.CreateUserFeedbackTemplateCommand;
import com.umc.product.feedback.domain.enums.UserFeedbackContext;
import com.umc.product.feedback.domain.enums.UserFeedbackTargetType;
import com.umc.product.form.domain.enums.QuestionType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateUserFeedbackTemplateRequest(
    @NotNull UserFeedbackContext context,
    @NotNull UserFeedbackTargetType targetType,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 500) String description,
    @JsonProperty("isActive") boolean isActive,
    Instant publishAt,
    @NotEmpty List<@NotNull @Valid SectionRequest> sections
) {

    public CreateUserFeedbackTemplateCommand toCommand(Long requesterMemberId) {
        return new CreateUserFeedbackTemplateCommand(
            requesterMemberId,
            context,
            targetType,
            title,
            description,
            isActive,
            publishAt,
            sections.stream().map(SectionRequest::toSection).toList()
        );
    }

    public record SectionRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 500) String description,
        @Positive long orderNo,
        @NotEmpty List<@NotNull @Valid QuestionRequest> questions
    ) {

        private CreateUserFeedbackTemplateCommand.Section toSection() {
            return new CreateUserFeedbackTemplateCommand.Section(
                title, description, orderNo, questions.stream().map(QuestionRequest::toQuestion).toList()
            );
        }
    }

    public record QuestionRequest(
        @NotNull QuestionType type,
        @NotBlank @Size(max = 500) String title,
        @Size(max = 1000) String description,
        @JsonProperty("isRequired") @NotNull Boolean isRequired,
        @Positive long orderNo,
        @NotNull List<@NotNull @Valid OptionRequest> options
    ) {

        private CreateUserFeedbackTemplateCommand.Question toQuestion() {
            return new CreateUserFeedbackTemplateCommand.Question(
                type, title, description, isRequired, orderNo, options.stream().map(OptionRequest::toOption).toList()
            );
        }
    }

    public record OptionRequest(@NotBlank @Size(max = 500) String content, @Positive long orderNo) {

        private CreateUserFeedbackTemplateCommand.Option toOption() {
            return new CreateUserFeedbackTemplateCommand.Option(content, orderNo);
        }
    }
}
