package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.SubmitRecruitingApplicationV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationEligibilityV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationSubmittedV2Response;
import com.umc.product.recruiting.application.port.in.command.SubmitRecruitingApplicationV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationEligibilityUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/applications")
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 지원하기", description = "로그인한 지원자가 자기 학교의 모집 공고에 지원합니다.")
public class RecruitingApplicationV2Controller {

    private final GetRecruitingApplicationEligibilityUseCase getEligibilityUseCase;
    private final SubmitRecruitingApplicationV2UseCase submitApplicationUseCase;

    @GetMapping("/eligibility")
    @Operation(
        operationId = "RECRUITING-APPLICATION-201",
        summary = "공고 지원 가능 여부 조회",
        description = "로그인한 회원이 공고에 지금 지원할 수 있는지와 지원할 수 없는 사유를 모두 조회합니다. 공고 ID는 회차 ID입니다. "
            + "진행 중·마감 탭에 보이지 않는 공고는 RECRUITING-0002(404)를 응답합니다. "
            + "다른 학교 공고는 404가 아니라 NOT_MY_SCHOOL 사유로 응답합니다. 회원에게 학교가 없으면 MEMBER-0009를 응답합니다."
    )
    public RecruitingApplicationEligibilityV2Response getEligibility(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @RequestParam Long noticeId
    ) {
        return RecruitingApplicationEligibilityV2Response.from(
            getEligibilityUseCase.getEligibility(memberPrincipal.getMemberId(), noticeId)
        );
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        operationId = "RECRUITING-APPLICATION-202",
        summary = "지원서 제출",
        description = "로그인한 회원이 내 학교 공고에 지원서를 한 번에 제출합니다. 임시저장은 없습니다. "
            + "지원서 이메일은 회원 계정 이메일이고, 2지망은 없습니다. 지원할 수 없으면 첫 사유의 409를 응답합니다: "
            + "RECRUITING-0331(내 학교 공고 아님) · 0332(마감) · 0301(이미 지원) · 0302(같은 기수 다른 학교 지원) · "
            + "0303(같은 기수 진행 중 지원). 희망 파트 밖 문항에 답하면 RECRUITING-0324, 면접 칸 밖 시각은 RECRUITING-0333, "
            + "필수 문항을 빠뜨리면 FORM-0010(400)이고, 이때 아무것도 저장하지 않습니다. "
            + "탭에 보이지 않는 공고는 RECRUITING-0002(404)입니다."
    )
    public RecruitingApplicationSubmittedV2Response submit(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @Valid @RequestBody SubmitRecruitingApplicationV2Request request,
        HttpServletRequest servletRequest
    ) {
        return RecruitingApplicationSubmittedV2Response.from(submitApplicationUseCase.submit(
            request.toCommand(memberPrincipal.getMemberId(), servletRequest.getRemoteAddr())
        ));
    }
}
