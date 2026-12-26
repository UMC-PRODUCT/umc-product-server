package com.umc.product.recruiting.adapter.in.web.v2;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.PrepareSchoolLogoV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.RecruitingSchoolV2Request;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolLogoV2UseCase;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolV2UseCase;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase.SchoolSort;
import com.umc.product.recruiting.application.port.in.query.dto.RecruitingSchoolV2Info;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/recruiting/admin/gisus/{gisuId}")
@Tag(name = "Recruiting V2 | 학교 관리", description = "기수별 학교 참여와 학교 정보, 로고를 관리합니다.")
public class RecruitingSchoolV2Controller {

    private final RecruitingSchoolV2QueryUseCase schools;
    private final ManageRecruitingSchoolLogoV2UseCase logos;

    private final ManageRecruitingSchoolV2UseCase manageSchools;

    @PostMapping("/schools")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        operationId = "RECRUITING-ADMIN-213",
        summary = "기수별 학교 등록",
        description = "학교를 등록하거나 기존 학교를 해당 기수에 연결합니다."
    )
    public SchoolDetailInfo register(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @RequestBody @Valid RecruitingSchoolV2Request.Register request
    ) {
        return manageSchools.register(member.getMemberId(), gisuId, challengerRoleId, request.schoolId(),
            request.toCommand());
    }

    @PatchMapping("/schools/{schoolId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-214",
        summary = "기수별 학교 정보 수정",
        description = "중앙 운영진과 대상 학교를 관리하는 지부·학교 운영진이 기수별 학교 정보와 로고를 수정합니다."
            + " 본문에 조회한 revision을 보내면 버전 충돌 시 409를 반환합니다."
    )
    public SchoolDetailInfo update(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @PathVariable @Positive Long schoolId,
        @RequestBody @Valid RecruitingSchoolV2Request.Update request
    ) {
        return manageSchools.update(member.getMemberId(), gisuId, challengerRoleId, schoolId, request.toCommand(),
            request.removeLogo(), RecruitingSchoolV2Request.parseRevision(request.revision()));
    }

    @DeleteMapping("/schools/{schoolId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
        operationId = "RECRUITING-ADMIN-215",
        summary = "학교 기수 참여 해제",
        description = "해당 기수의 학교 참여를 해제합니다. 쿼리에 조회한 revision을 보내면 버전 충돌 시 409를 반환합니다."
    )
    public void remove(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @PathVariable @Positive Long schoolId,
        @RequestParam(required = false) @Pattern(regexp = RecruitingSchoolV2Request.REVISION_PATTERN) String revision
    ) {
        manageSchools.remove(member.getMemberId(), gisuId, challengerRoleId, schoolId,
            RecruitingSchoolV2Request.parseRevision(revision));
    }

    @GetMapping("/schools")
    @Operation(
        operationId = "RECRUITING-ADMIN-211",
        summary = "기수별 학교 목록 조회",
        description = "대상 기수의 참여 학교를 검색하고 페이지로 조회합니다."
    )
    public SchoolPageResponse list(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @RequestParam(required = false) @Positive Long chapterId,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "NAME_ASC") SchoolSort sort,
        @RequestParam(defaultValue = "0") @PositiveOrZero int page,
        @RequestParam(defaultValue = "20") @Positive @Max(100) int size
    ) {
        return SchoolPageResponse.from(
            schools.search(member.getMemberId(), gisuId, challengerRoleId, chapterId, keyword, sort, page, size));
    }

    @GetMapping("/schools/{schoolId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-212",
        summary = "기수별 학교 상세 조회",
        description = "학교 기본 정보와 대상 기수의 지부 배정을 조회합니다."
    )
    public SchoolResponse detail(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @PathVariable @Positive Long schoolId
    ) {
        return SchoolResponse.from(schools.getById(member.getMemberId(), gisuId, challengerRoleId, schoolId));
    }

    @PostMapping("/school-logo-uploads")
    @Operation(
        operationId = "RECRUITING-ADMIN-216",
        summary = "학교 로고 업로드 준비",
        description = "기존 학교 편집 시 schoolId를 보내고, 신규 학교 등록 시에는 생략합니다."
    )
    public FileUploadInfo prepareLogo(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @RequestParam(required = false) @Positive Long schoolId,
        @RequestBody @Valid PrepareSchoolLogoV2Request request
    ) {
        return logos.prepare(member.getMemberId(), gisuId, challengerRoleId, schoolId, request.fileName(),
            request.contentType(), request.fileSize());
    }

    @PutMapping("/school-logo-uploads/{fileId}/confirmation")
    @Operation(
        operationId = "RECRUITING-ADMIN-217",
        summary = "학교 로고 업로드 완료",
        description = "기존 학교 편집 시 업로드를 준비할 때와 같은 schoolId를 보냅니다."
    )
    public SchoolLogoConfirmationResponse confirmLogo(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @PathVariable String fileId,
        @RequestParam(required = false) @Positive Long schoolId
    ) {
        logos.confirm(member.getMemberId(), gisuId, challengerRoleId, schoolId, fileId);
        return new SchoolLogoConfirmationResponse(fileId);
    }

    public record SchoolLogoConfirmationResponse(String fileId) {
    }

    public record SchoolResponse(@JsonUnwrapped SchoolDetailInfo school, long memberCount, boolean canEdit) {

        public static SchoolResponse from(RecruitingSchoolV2Info info) {
            return new SchoolResponse(info.school(), info.memberCount(), info.canEdit());
        }
    }

    public record SchoolPageResponse(List<SchoolResponse> schools, int page, int size, long totalElements,
                                     int totalPages) {

        public static SchoolPageResponse from(Page<RecruitingSchoolV2Info> page) {
            return new SchoolPageResponse(page.map(SchoolResponse::from).getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
        }
    }
}
