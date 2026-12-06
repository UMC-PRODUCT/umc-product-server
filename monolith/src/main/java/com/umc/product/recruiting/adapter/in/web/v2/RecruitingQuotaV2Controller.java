package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.RecruitingQuotaPreviewV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.RecruitingQuotaSaveV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingQuotaPreviewV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingQuotaV2Response;
import com.umc.product.recruiting.application.port.in.command.SaveRecruitingQuotaV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingQuotaPreviewV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingQuotaV2UseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v2/recruiting/admin/gisus")
@Validated
@RequiredArgsConstructor
@Tag(name = "Recruiting V2 | TO 설정", description = "리크루팅 V2 TO(모집 인원) 설정 API")
public class RecruitingQuotaV2Controller {

    private final GetRecruitingQuotaV2UseCase getRecruitingQuotaV2UseCase;
    private final SaveRecruitingQuotaV2UseCase saveRecruitingQuotaV2UseCase;
    private final GetRecruitingQuotaPreviewV2UseCase getRecruitingQuotaPreviewV2UseCase;

    @GetMapping("/{gisuId}/quotas")
    @Operation(
        operationId = "RECRUITING-ADMIN-211",
        summary = "기수 TO 조회",
        description = "대상 기수의 학교별 트랙 TO(모집 인원)를 조회합니다."
    )
    public RecruitingQuotaV2Response getQuotas(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) Long chapterId
    ) {
        return RecruitingQuotaV2Response.from(
            getRecruitingQuotaV2UseCase.get(gisuId, chapterId, memberPrincipal.getMemberId())
        );
    }

    @PatchMapping("/{gisuId}/quotas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
        operationId = "RECRUITING-ADMIN-212",
        summary = "기수 TO 일괄 저장",
        description = "대상 기수의 학교별 트랙 TO(모집 인원)를 일괄 저장합니다."
    )
    public void saveQuotas(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId,
        @RequestBody @Valid RecruitingQuotaSaveV2Request request
    ) {
        saveRecruitingQuotaV2UseCase.save(request.toCommand(gisuId, memberPrincipal.getMemberId()));
    }

    @PostMapping("/{gisuId}/quota-previews")
    @Operation(
        operationId = "RECRUITING-ADMIN-213",
        summary = "자동 배정안 계산",
        description = "지원자 비율을 기반으로 PM:Design:PE=1:1:5 비율의 TO 자동 배정안을 계산합니다. 저장하지 않습니다."
    )
    public RecruitingQuotaPreviewV2Response computeQuotaPreview(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId,
        @RequestBody(required = false) RecruitingQuotaPreviewV2Request request
    ) {
        Long chapterId = request != null ? request.chapterId() : null;
        return RecruitingQuotaPreviewV2Response.from(
            getRecruitingQuotaPreviewV2UseCase.computePreview(gisuId, chapterId, memberPrincipal.getMemberId())
        );
    }
}
