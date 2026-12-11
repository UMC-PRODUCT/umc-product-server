package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingActivityPartCurriculumResponse;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingActivityPartCurriculumUseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/recruiting/admin/gisus/{gisuId}/activity-parts/{partId}/curriculums")
@Tag(name = "Recruiting V2 | 커리큘럼·워크북")
public class RecruitingActivityPartCurriculumV2Controller {

    private final GetRecruitingActivityPartCurriculumUseCase getCurriculums;

    @GetMapping
    @Operation(operationId = "RECRUITING-ADMIN-235", summary = "활동 파트별 커리큘럼 편집 조회")
    public RecruitingActivityPartCurriculumResponse get(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @PathVariable @Positive Long partId,
        @RequestParam(required = false) @Positive Long challengerRoleId
    ) {
        var info = getCurriculums.get(member.getMemberId(), gisuId, challengerRoleId, partId);
        return RecruitingActivityPartCurriculumResponse.from(info.part(), info.curriculum());
    }
}
