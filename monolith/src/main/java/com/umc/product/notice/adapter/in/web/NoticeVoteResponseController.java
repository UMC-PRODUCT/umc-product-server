package com.umc.product.notice.adapter.in.web;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.authorization.adapter.in.aspect.CheckAccess;
import com.umc.product.authorization.domain.PermissionType;
import com.umc.product.authorization.domain.ResourceType;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.notice.adapter.in.web.dto.request.SubmitNoticeVoteResponseRequest;
import com.umc.product.notice.adapter.in.web.dto.request.UpdateNoticeVoteResponseRequest;
import com.umc.product.notice.application.port.in.command.ManageNoticeVoteResponseUseCase;
import com.umc.product.notice.application.port.in.query.GetNoticeContentUseCase;
import com.umc.product.notice.application.port.in.query.dto.NoticeVoteParticipantsInfo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequestMapping("/api/v1/notices")
@RequiredArgsConstructor
@Tag(name = "Notice | 공지사항 투표", description = "공지사항 투표 응답과 실명 투표 참여자 명단을 관리합니다.")
public class NoticeVoteResponseController {

    private final ManageNoticeVoteResponseUseCase manageNoticeVoteResponseUseCase;
    private final GetNoticeContentUseCase getNoticeContentUseCase;

    @PostMapping("/{noticeId}/votes/responses")
    @Operation(
        operationId = "NOTICE-VOTE-001",
        summary = "공지사항 투표 응답 제출",
        description = """
            공지사항 투표에 응답을 제출합니다.
            - 투표 기간(OPEN) 내에서만 가능합니다. 시작 전이면 `VOTE_NOT_STARTED`, 종료 후면 `VOTE_CLOSED`.
            - 이미 제출한 응답이 있으면 `FORM_RESPONSE_ALREADY_EXISTS`. 수정 또는 취소는 PUT을 사용하세요.
            - 단일 선택(RADIO) 투표는 `optionIds`에 1개, 복수 선택(CHECKBOX)은 여러 개.
            """
    )
    public void submitVoteResponse(
        @PathVariable Long noticeId,
        @RequestBody @Valid SubmitNoticeVoteResponseRequest request,
        @CurrentMember MemberPrincipal memberPrincipal
    ) {
        manageNoticeVoteResponseUseCase.submit(
            request.toCommand(noticeId, memberPrincipal.getMemberId())
        );
    }

    @PutMapping("/{noticeId}/votes/responses")
    @Operation(
        operationId = "NOTICE-VOTE-002",
        summary = "공지사항 투표 응답 수정/취소",
        description = """
            기존에 제출한 공지사항 투표 응답의 선택지를 교체하거나 취소합니다.
            - 투표 기간(OPEN) 내에서만 가능합니다.
            - `optionIds`를 비어있는 배열 `[]` 로 보내면 기존 응답이 취소됩니다 (응답 삭제).
            - 비어있지 않으면 기존 응답이 새 선택지로 교체됩니다.
            - 기존 응답이 없으면 `FORM_RESPONSE_NOT_FOUND`.
            """
    )
    public void updateOrCancelVoteResponse(
        @PathVariable Long noticeId,
        @RequestBody @Valid UpdateNoticeVoteResponseRequest request,
        @CurrentMember MemberPrincipal memberPrincipal
    ) {
        manageNoticeVoteResponseUseCase.updateOrCancel(
            request.toCommand(noticeId, memberPrincipal.getMemberId())
        );
    }

    @CheckAccess(resourceType = ResourceType.NOTICE, resourceId = "#noticeId", permission = PermissionType.READ)
    @GetMapping("/{noticeId}/vote/participants")
    @Operation(
        operationId = "NOTICE-VOTE-003",
        summary = "실명 투표의 선택지별 참여자 명단 조회",
        description = """
            공지를 볼 수 있는 회원이 실명 투표의 선택지별 참여자를 조회합니다.
            `optionId`를 생략하면 모든 선택지를 반환합니다. 복수 선택한 회원은 선택한 각 명단에 표시됩니다.
            명단에는 회원 ID, 이름, 닉네임, 프로필 이미지 URL과 소속명을 담습니다.
            소속명은 최신 활동 기수의 지부명이며, 지부가 없으면 프로필 학교명을 사용합니다.
            회원 정보가 삭제된 응답자는 명단에-서 제외하며, 표시할 참여자가 없는 선택지는 빈 명단을 반환합니다.
            공지 열람 권한이 없거나 익명 투표이면 403을 반환합니다.
            연결된 투표가 없거나 해당 투표에 속하지 않는 선택지를 지정하면 404를 반환합니다.
            """
    )
    public NoticeVoteParticipantsInfo getVoteParticipants(
        @PathVariable Long noticeId,
        @Parameter(description = "이 투표에서 조회할 선택지 ID") @RequestParam(required = false) Long optionId
    ) {
        return getNoticeContentUseCase.getVoteParticipants(noticeId, optionId);
    }
}
