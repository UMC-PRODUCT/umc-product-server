package com.umc.product.recruiting.adapter.in.web.v2;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.common.domain.enums.ChallengerPart;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.DetailInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.PartInfo;
import com.umc.product.curriculum.application.port.in.query.dto.CurriculumSettingsInfo.SummaryInfo;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.ReplaceRecruitingCurriculumV2Request;
import com.umc.product.recruiting.application.port.in.command.ReplaceRecruitingCurriculumV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingCurriculumV2UseCase;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/recruiting/admin/gisus/{gisuId}/curriculums")
@Tag(name = "Recruiting V2 | 커리큘럼·워크북", description = "기수별 커리큘럼과 워크북을 조회하고 파트별 설정을 한 번에 저장합니다.")
public class RecruitingCurriculumV2Controller {

    private final GetRecruitingCurriculumV2UseCase curriculums;

    private final ReplaceRecruitingCurriculumV2UseCase replaceCurriculum;

    @PutMapping("/parts/{part}")
    @Operation(
        operationId = "RECRUITING-ADMIN-234",
        summary = "파트별 커리큘럼 일괄 저장",
        description = "중앙 운영진이 현재 버전을 확인하고 커리큘럼, 주차와 워크북 순서, 미션 변경을 저장합니다."
    )
    public PartInfo replacePart(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                                @PathVariable @Positive Long gisuId,
                                @RequestParam(required = false) @Positive Long challengerRoleId,
                                @PathVariable ChallengerPart part,
                                @RequestBody @Valid ReplaceRecruitingCurriculumV2Request request) {
        return replaceCurriculum.replace(member.getMemberId(), gisuId, challengerRoleId, part, request.toCommand());
    }

    @GetMapping
    @Operation(
        operationId = "RECRUITING-ADMIN-231",
        summary = "기수별 커리큘럼 목록 조회",
        description = "대상 기수의 운영진이 파트별 커리큘럼과 주차별 워크북·미션 수를 조회합니다."
    )
    public List<SummaryInfo> list(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                                @PathVariable @Positive Long gisuId,
                                @RequestParam(required = false) @Positive Long challengerRoleId) {
        return curriculums.list(member.getMemberId(), gisuId, challengerRoleId);
    }

    @GetMapping("/{curriculumId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-232",
        summary = "커리큘럼 상세 조회",
        description = "대상 기수의 운영진이 커리큘럼의 주차별 워크북과 미션을 조회합니다."
    )
    public DetailInfo getById(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                              @PathVariable @Positive Long gisuId,
                              @RequestParam(required = false) @Positive Long challengerRoleId,
                              @PathVariable @Positive Long curriculumId) {
        return curriculums.getById(member.getMemberId(), gisuId, challengerRoleId, curriculumId);
    }

    @GetMapping("/parts/{part}")
    @Operation(
        operationId = "RECRUITING-ADMIN-233",
        summary = "파트별 커리큘럼 편집 데이터 조회",
        description = "선택한 파트의 편집용 데이터와 현재 버전을 조회합니다."
    )
    public PartInfo getPart(@Parameter(hidden = true) @CurrentMember MemberPrincipal member,
                           @PathVariable @Positive Long gisuId,
                           @RequestParam(required = false) @Positive Long challengerRoleId,
                           @PathVariable ChallengerPart part) {
        return curriculums.getPart(member.getMemberId(), gisuId, challengerRoleId, part);
    }
}
