package com.umc.product.recruiting.adapter.in.web.v2;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.organization.application.port.in.query.dto.chapter.ChapterAssignmentsInfo;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.ReplaceChapterAssignmentsV2Request;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingChapterAssignmentsV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingChapterAssignmentsV2UseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/recruiting/admin/gisus/{gisuId}/chapter-assignments")
@Tag(name = "Recruiting V2 | 지부·학교 배정", description = "기수별 지부와 학교 배정을 조회하고 한 번에 저장합니다.")
public class RecruitingChapterAssignmentsV2Controller {

    private final GetRecruitingChapterAssignmentsV2UseCase getAssignments;
    private final ReplaceRecruitingChapterAssignmentsV2UseCase replaceAssignments;

    @GetMapping
    @Operation(
        operationId = "RECRUITING-ADMIN-221",
        summary = "기수별 지부와 학교 배정 조회",
        description = "중앙 운영진과 지부장이 지부별 학교, 미배정 학교, 편집 버전을 조회합니다."
    )
    public ChapterAssignmentsInfo get(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                                      @PathVariable @Positive Long gisuId,
                                      @RequestParam(required = false) @Positive Long challengerRoleId) {
        return getAssignments.getByGisuId(member.getMemberId(), gisuId, challengerRoleId);
    }

    @PutMapping
    @Operation(
        operationId = "RECRUITING-ADMIN-222",
        summary = "기수별 지부와 학교 배정 일괄 저장",
        description = "중앙 운영진이 편집 버전을 확인하고 지부 변경과 학교 이동을 한 번에 반영합니다."
    )
    public ChapterAssignmentsInfo replace(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                                          @PathVariable @Positive Long gisuId,
                                          @RequestParam(required = false) @Positive Long challengerRoleId,
                                          @RequestBody @Valid ReplaceChapterAssignmentsV2Request request) {
        return replaceAssignments.replace(member.getMemberId(), gisuId, challengerRoleId, request.toCommand());
    }
}
