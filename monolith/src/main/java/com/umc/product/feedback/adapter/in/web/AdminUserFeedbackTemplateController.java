package com.umc.product.feedback.adapter.in.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.feedback.adapter.in.web.dto.request.ChangeUserFeedbackTemplateVisibilityRequest;
import com.umc.product.feedback.adapter.in.web.dto.request.CreateUserFeedbackTemplateRequest;
import com.umc.product.feedback.application.port.in.command.ChangeUserFeedbackTemplateVisibilityUseCase;
import com.umc.product.feedback.application.port.in.command.CreateUserFeedbackTemplateUseCase;
import com.umc.product.feedback.application.port.in.command.DeleteUserFeedbackTemplateUseCase;
import com.umc.product.feedback.application.port.in.command.dto.DeleteUserFeedbackTemplateCommand;
import com.umc.product.feedback.application.port.in.query.ListAdminUserFeedbackTemplatesUseCase;
import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;
import com.umc.product.feedback.application.port.in.query.dto.UserFeedbackTemplateVisibilityInfo;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/user-feedbacks/admin/templates")
@RequiredArgsConstructor
@Tag(name = "UserFeedback | 만족도 조사 관리")
public class AdminUserFeedbackTemplateController {

    private final ListAdminUserFeedbackTemplatesUseCase listAdminUserFeedbackTemplatesUseCase;
    private final CreateUserFeedbackTemplateUseCase createUserFeedbackTemplateUseCase;
    private final ChangeUserFeedbackTemplateVisibilityUseCase changeUserFeedbackTemplateVisibilityUseCase;
    private final DeleteUserFeedbackTemplateUseCase deleteUserFeedbackTemplateUseCase;

    @GetMapping
    @Operation(summary = "만족도 조사 목록 조회", description = "SUPER_ADMIN 전용. 등록일 내림차순으로 조회.")
    public List<AdminUserFeedbackTemplateInfo> listTemplates(@CurrentMember MemberPrincipal memberPrincipal) {
        return listAdminUserFeedbackTemplatesUseCase.listTemplates(memberPrincipal.getMemberId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "만족도 조사 등록", description = "SUPER_ADMIN 전용. 설문 등록 시 공개 시작 시각 지정 가능.")
    public AdminUserFeedbackTemplateInfo createTemplate(
        @CurrentMember MemberPrincipal memberPrincipal,
        @Valid @RequestBody CreateUserFeedbackTemplateRequest request
    ) {
        return createUserFeedbackTemplateUseCase.create(request.toCommand(memberPrincipal.getMemberId()));
    }

    @PatchMapping("/{templateId}/visibility")
    @Operation(summary = "만족도 조사 공개 여부 변경", description = "SUPER_ADMIN 전용. 등록 시 지정한 공개 시작 시각 적용.")
    public UserFeedbackTemplateVisibilityInfo changeVisibility(
        @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long templateId,
        @Valid @RequestBody ChangeUserFeedbackTemplateVisibilityRequest request
    ) {
        return changeUserFeedbackTemplateVisibilityUseCase.changeVisibility(
            request.toCommand(memberPrincipal.getMemberId(), templateId)
        );
    }

    @DeleteMapping("/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "만족도 조사 삭제", description = "SUPER_ADMIN 전용. 응답이 없는 설문만 삭제.")
    public void deleteTemplate(@CurrentMember MemberPrincipal memberPrincipal, @PathVariable Long templateId) {
        deleteUserFeedbackTemplateUseCase.delete(new DeleteUserFeedbackTemplateCommand(memberPrincipal.getMemberId(), templateId));
    }
}
