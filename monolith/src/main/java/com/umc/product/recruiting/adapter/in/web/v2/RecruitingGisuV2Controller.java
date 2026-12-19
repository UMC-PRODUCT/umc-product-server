package com.umc.product.recruiting.adapter.in.web.v2;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.CreateRecruitingGisuV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.request.UpdateRecruitingGisuV2Request;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuDetailV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuV2Response;
import com.umc.product.recruiting.adapter.in.web.v2.dto.response.RecruitingGisuWithPartsV2Response;
import com.umc.product.recruiting.application.port.in.command.ManageRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.query.GetRecruitingGisuDetailV2UseCase;
import com.umc.product.recruiting.application.port.in.query.ListRecruitingGisuV2UseCase;
import com.umc.product.recruiting.application.port.in.query.dto.GisuCreationEligibilityV2Info;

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
@Tag(name = "Recruiting V2 | 기수 설정", description = "리크루팅 관리자용 기수 목록과 상세를 조회하고 기수를 생성·수정·삭제합니다.")
public class RecruitingGisuV2Controller {

    private final GetRecruitingGisuDetailV2UseCase getRecruitingGisuDetailV2UseCase;

    private final ListRecruitingGisuV2UseCase listRecruitingGisuV2UseCase;

    private final ManageRecruitingGisuV2UseCase manageRecruitingGisuV2UseCase;

    @GetMapping("/creation-eligibility")
    @Operation(
        operationId = "RECRUITING-ADMIN-206",
        summary = "새 기수 생성 가능 여부 조회",
        description = "선택한 직책과 최근 기수 활동 종료일을 기준으로 생성 가능 여부와 최초 가능 시각을 반환합니다."
    )
    public GisuCreationEligibilityV2Info getCreationEligibility(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @RequestParam(required = false) @Positive Long challengerRoleId
    ) {
        return listRecruitingGisuV2UseCase.getCreationEligibility(member.getMemberId(), challengerRoleId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        operationId = "RECRUITING-ADMIN-203",
        summary = "리크루팅 관리자 기수 생성",
        description = "기존 기수의 총괄·부총괄 직책을 선택한 운영진과 슈퍼 관리자가 최근 기수 활동 종료일 50일 전부터 새 기수의 공식 리크루팅 기간과 활동 기간을 등록합니다."
    )
    public RecruitingGisuWithPartsV2Response createGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @Parameter(description = "선택한 본인 직책 ID입니다. 슈퍼 관리자 모드는 생략합니다.")
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @RequestBody @Valid CreateRecruitingGisuV2Request request
    ) {
        return RecruitingGisuWithPartsV2Response.from(manageRecruitingGisuV2UseCase.create(member.getMemberId(),
            challengerRoleId, request.toCommand(), request.partNames()));
    }

    @PatchMapping("/{gisuId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-204",
        summary = "리크루팅 관리자 기수 정보 수정",
        description = "대상 기수 관리자가 기수 번호, 공식 리크루팅 기간, 활동 기간 또는 파트 이름을 변경합니다. 모집 시작 전 deletePartIds로 지정한 파트와 연결된 커리큘럼을 삭제합니다."
    )
    public RecruitingGisuV2Response updateGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId,
        @RequestBody @Valid UpdateRecruitingGisuV2Request request
    ) {
        return RecruitingGisuV2Response.from(manageRecruitingGisuV2UseCase.update(member.getMemberId(), gisuId,
            challengerRoleId,
            request.toCommand(), request.partChanges(), request.deletePartIds()));
    }

    @DeleteMapping("/{gisuId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
        operationId = "RECRUITING-ADMIN-205",
        summary = "리크루팅 관리자 기수 삭제",
        description = "대상 기수 관리자가 공식 리크루팅 시작 전 연결 데이터가 없는 기수를 삭제합니다. 미설정 기수에는 활동 종료 시각을 적용합니다."
    )
    public void deleteGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal member,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId
    ) {
        manageRecruitingGisuV2UseCase.delete(member.getMemberId(), gisuId, challengerRoleId);
    }

    @GetMapping
    @Operation(
        operationId = "RECRUITING-ADMIN-202",
        summary = "리크루팅 관리자 기수 목록 조회",
        description = "총괄·부총괄과 슈퍼 관리자는 전체 기수를, 그 외 운영진은 선택한 직책이 속한 기수를 조회합니다."
    )
    public List<RecruitingGisuV2Response> listGisus(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @Parameter(description = "선택한 본인 직책 ID입니다. 슈퍼 관리자 모드는 생략합니다.")
        @RequestParam(required = false) @Positive Long challengerRoleId
    ) {
        return listRecruitingGisuV2UseCase.list(memberPrincipal.getMemberId(), challengerRoleId).stream()
            .map(RecruitingGisuV2Response::from)
            .toList();
    }

    @GetMapping("/{gisuId}")
    @Operation(
        operationId = "RECRUITING-ADMIN-201",
        summary = "리크루팅 관리자 기수 상세 조회",
        description = "총괄단과 슈퍼 관리자는 모든 기수, 그 외 운영진은 직책이 있는 기수를 조회합니다."
    )
    public RecruitingGisuDetailV2Response getGisu(
        @Parameter(hidden = true) @CurrentMember MemberPrincipal memberPrincipal,
        @PathVariable @Positive Long gisuId,
        @RequestParam(required = false) @Positive Long challengerRoleId
    ) {
        return RecruitingGisuDetailV2Response.from(
            getRecruitingGisuDetailV2UseCase.getById(gisuId, memberPrincipal.getMemberId(), challengerRoleId)
        );
    }
}
