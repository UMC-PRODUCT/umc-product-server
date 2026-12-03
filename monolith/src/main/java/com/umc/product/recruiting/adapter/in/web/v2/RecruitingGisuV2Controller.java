package com.umc.product.recruiting.adapter.in.web.v2;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuDetailV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuV2Response;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListRecruitingGisuV2UseCase;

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

    private final GetRecruitingGisuDetailV2UseCase getRecruitingGisuDetailV2UseCase;

    private final ListRecruitingGisuV2UseCase listRecruitingGisuV2UseCase;

    @GetMapping
    @Operation(operationId = "RECRUITING-ADMIN-202", summary = "리크루팅 관리자 기수 목록 조회")
    public List<RecruitingGisuV2Response> listGisus(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal
    ) {
        return listRecruitingGisuV2UseCase.list(memberPrincipal.getMemberId()).stream()
            .map(RecruitingGisuV2Response::from)
            .toList();
    }

    @GetMapping("/{gisuId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-201",
        summary = "리크루팅 관리자 기수 상세 조회",
        description = "대상 기수의 중앙운영사무국 구성원과 SUPER_ADMIN이 기수 정보와 편집·삭제 권한을 조회합니다."
    )
    public RecruitingGisuDetailV2Response getGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId
    ) {
        return RecruitingGisuDetailV2Response.from(
            getRecruitingGisuDetailV2UseCase.getById(gisuId, memberPrincipal.getMemberId())
        );
    }
}
