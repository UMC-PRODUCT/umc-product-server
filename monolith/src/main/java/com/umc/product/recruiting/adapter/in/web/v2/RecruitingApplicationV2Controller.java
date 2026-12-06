package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingApplicationEligibilityV2Response;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingApplicationEligibilityUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/applications")
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 지원하기", description = "로그인한 지원자가 자기 학교의 모집 공고에 지원합니다.")
public class RecruitingApplicationV2Controller {

    private final GetRecruitingApplicationEligibilityUseCase getEligibilityUseCase;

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
}
