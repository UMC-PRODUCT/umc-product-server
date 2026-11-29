package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuDetailResponse;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/admin/gisus")
@Validated
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | 기수 설정", description = "리크루팅 관리자용 기수 설정을 조회합니다.")
public class RecruitingGisuV2Controller {

    private final GetRecruitingGisuDetailUseCase getRecruitingGisuDetailUseCase;

    @GetMapping("/{gisuId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-201",
        summary = "리크루팅 관리자 기수 상세 조회",
        description = "대상 기수의 중앙운영사무국 구성원과 SUPER_ADMIN이 기수 정보와 편집·삭제 권한을 조회합니다."
    )
    public RecruitingGisuDetailResponse getGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId
    ) {
        return RecruitingGisuDetailResponse.from(
            getRecruitingGisuDetailUseCase.getById(gisuId, memberPrincipal.getMemberId())
        );
    }
}
