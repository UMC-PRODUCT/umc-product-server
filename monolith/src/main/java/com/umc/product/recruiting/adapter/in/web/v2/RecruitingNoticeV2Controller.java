package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingClosedNoticesV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingNoticeDetailV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingOpenNoticeV2Response;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingNoticeV2UseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/notices")
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 모집 공고", description = "로그인한 지원자가 자기 학교의 모집 공고를 조회합니다.")
public class RecruitingNoticeV2Controller {

    private final GetRecruitingNoticeV2UseCase getRecruitingNoticeV2UseCase;

    @GetMapping("/open")
    @Operation(
        operationId = "RECRUITING-NOTICE-201",
        summary = "진행 중인 모집 공고 조회",
        description = "로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 지금 서류를 접수하는 공고 하나를 조회합니다. "
            + "접수 시작 전 공고는 보이지 않습니다. 진행 중인 공고가 없으면 notice가 null이고, "
            + "기수 사이 공백기면 generation도 null입니다. 회원에게 학교가 없으면 MEMBER-0009를 응답합니다."
    )
    public RecruitingOpenNoticeV2Response getOpenNotice(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return RecruitingOpenNoticeV2Response.from(
            getRecruitingNoticeV2UseCase.getOpenNotice(memberPrincipal.getMemberId())
        );
    }

    @GetMapping("/closed")
    @Operation(
        operationId = "RECRUITING-NOTICE-202",
        summary = "마감된 모집 공고 목록 조회",
        description = "로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 중 마감된 공고를 "
            + "정규 모집 → 추가 모집 1차 → 2차 순으로 조회합니다. 초안은 제외합니다. "
            + "마감된 공고가 없으면 notices가 빈 배열이고, 기수 사이 공백기면 generation도 null입니다. "
            + "회원에게 학교가 없으면 MEMBER-0009를 응답합니다."
    )
    public RecruitingClosedNoticesV2Response getClosedNotices(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return RecruitingClosedNoticesV2Response.from(
            getRecruitingNoticeV2UseCase.getClosedNotices(memberPrincipal.getMemberId())
        );
    }

    @GetMapping("/{noticeId}")
    @Operation(
        operationId = "RECRUITING-NOTICE-203",
        summary = "모집 공고 본문 조회",
        description = "로그인한 회원의 학교가 오늘 날짜의 기수에 올린 공고 본문을 조회합니다. 공고 ID는 회차 ID입니다. "
            + "진행 중·마감 탭에 보이는 공고만 볼 수 있습니다. 진행 중 공고는 /notices/open이 보여주는 공고뿐이고, "
            + "그 밖의 공고(다른 학교·지난 기수·기수 사이 공백기·초안·접수 시작 전·고르지 않은 진행 중 공고·없는 공고)는 "
            + "RECRUITING-0002(404)를 응답합니다."
    )
    public RecruitingNoticeDetailV2Response getNotice(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable Long noticeId
    ) {
        return RecruitingNoticeDetailV2Response.from(
            getRecruitingNoticeV2UseCase.getNotice(memberPrincipal.getMemberId(), noticeId)
        );
    }
}
