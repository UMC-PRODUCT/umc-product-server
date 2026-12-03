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

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.organization.application.port.in.query.dto.school.SchoolDetailInfo;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.PrepareSchoolLogoV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.RecruitingSchoolV2Request;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolLogoV2UseCase;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingSchoolV2UseCase;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase;
import com.umc.product.recruiting.application.port.in.query.RecruitingSchoolV2QueryUseCase.SchoolSort;
import com.umc.product.storage.application.port.in.command.dto.FileUploadInfo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v2/recruiting/admin/gisus/{gisuId}")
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
        @RequestBody @Valid RecruitingSchoolV2Request.Register request
    ) {
        return manageSchools.register(member.getMemberId(), gisuId, request.schoolId(), request.toCommand());
    }

    @PatchMapping("/schools/{schoolId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-214",
        summary = "기수별 학교 정보 수정",
        description = "해당 기수에 참여한 학교의 기본 정보와 로고를 수정합니다."
    )
    public SchoolDetailInfo update(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @PathVariable @Positive Long schoolId,
        @RequestBody @Valid RecruitingSchoolV2Request.Update request
    ) {
        return manageSchools.update(member.getMemberId(), gisuId, schoolId, request.toCommand(), request.removeLogo());
    }

    @DeleteMapping("/schools/{schoolId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
        operationId = "RECRUITING-ADMIN-215",
        summary = "학교 기수 참여 해제",
        description = "해당 기수의 학교 참여를 해제합니다."
    )
    public void remove(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @PathVariable @Positive Long schoolId
    ) {
        manageSchools.remove(member.getMemberId(), gisuId, schoolId);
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
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "NAME_ASC") SchoolSort sort,
        @RequestParam(defaultValue = "0") @PositiveOrZero int page,
        @RequestParam(defaultValue = "20") @Positive @Max(100) int size
    ) {
        return SchoolPageResponse.from(schools.search(member.getMemberId(), gisuId, keyword, sort, page, size));
    }

    @GetMapping("/schools/{schoolId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-212",
        summary = "기수별 학교 상세 조회",
        description = "학교 기본 정보와 대상 기수의 지부 배정을 조회합니다."
    )
    public SchoolDetailInfo detail(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @PathVariable @Positive Long schoolId
    ) {
        return schools.getById(member.getMemberId(), gisuId, schoolId);
    }

    @PostMapping("/school-logo-uploads")
    @Operation(
        operationId = "RECRUITING-ADMIN-216",
        summary = "학교 로고 업로드 준비",
        description = "학교 로고를 전송할 임시 URL과 파일 ID를 받습니다."
    )
    public FileUploadInfo prepareLogo(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestBody @Valid PrepareSchoolLogoV2Request request
    ) {
        return logos.prepare(member.getMemberId(), gisuId, request.fileName(), request.contentType(),
            request.fileSize());
    }

    @PutMapping("/school-logo-uploads/{fileId}/confirmation")
    @Operation(
        operationId = "RECRUITING-ADMIN-217",
        summary = "학교 로고 업로드 완료",
        description = "학교 로고의 업로드 성공 여부를 확인합니다."
    )
    public SchoolLogoConfirmationResponse confirmLogo(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @PathVariable String fileId
    ) {
        logos.confirm(member.getMemberId(), gisuId, fileId);
        return new SchoolLogoConfirmationResponse(fileId);
    }

    public record SchoolLogoConfirmationResponse(String fileId) {
    }

    public record SchoolPageResponse(List<SchoolDetailInfo> schools, int page, int size, long totalElements,
                                     int totalPages) {

        public static SchoolPageResponse from(Page<SchoolDetailInfo> page) {
            return new SchoolPageResponse(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages());
        }
    }
}
