package com.umc.product.feedback.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.feedback.application.port.in.query.ListAdminUserFeedbackTemplatesUseCase;
import com.umc.product.feedback.application.port.in.query.dto.AdminUserFeedbackTemplateInfo;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/user-feedbacks/admin/templates")
@RequiredArgsConstructor
@Tag(name = "UserFeedback | 만족도 조사 관리")
public class AdminUserFeedbackTemplateController {

    private final ListAdminUserFeedbackTemplatesUseCase listAdminUserFeedbackTemplatesUseCase;

    @GetMapping
    @Operation(summary = "만족도 조사 목록 조회", description = "SUPER_ADMIN 전용. 등록일 내림차순으로 조회.")
    public List<AdminUserFeedbackTemplateInfo> listTemplates(@CurrentMember MemberPrincipal memberPrincipal) {
        return listAdminUserFeedbackTemplatesUseCase.listTemplates(memberPrincipal.getMemberId());
    }
}
