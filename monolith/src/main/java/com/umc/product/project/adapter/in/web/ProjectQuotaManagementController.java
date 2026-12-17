package com.umc.product.project.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.umc.product.global.security.MemberPrincipal;
import com.umc.product.global.security.annotation.CurrentMember;
import com.umc.product.project.adapter.in.web.dto.request.SaveProjectQuotaManagementRequest;
import com.umc.product.project.adapter.in.web.dto.response.SaveProjectQuotaManagementResponse;
import com.umc.product.project.application.port.in.command.SaveProjectQuotaManagementUseCase;
import com.umc.product.project.application.port.in.query.GetProjectQuotaManagementUseCase;
import com.umc.product.project.application.port.in.query.dto.ProjectQuotaManagementInfo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/projects/admin/part-quotas")
@RequiredArgsConstructor
@Tag(name = "Project | 프로젝트 TO 관리")
public class ProjectQuotaManagementController {
    private final GetProjectQuotaManagementUseCase getProjectQuotaManagementUseCase;
    private final SaveProjectQuotaManagementUseCase saveProjectQuotaManagementUseCase;

    @GetMapping
    @Operation(operationId = "PROJECT-QUOTAS-001", summary = "프로젝트 TO 관리 화면 조회", description = """
        최고관리자는 전체 기수, 총괄·부총괄은 소속 기수의 전 지부, 지부장은 소속 기수·지부의 TO를 수정·저장합니다.
        지부장의 지부 탭은 본인 지부가 먼저이며 chapterId 생략 시 본인 지부를 선택합니다.
        지부·학교 선택지, 파트별 인원·TO 합계, 필터 결과와 전체 지부 합계, 프로젝트별 셀을 한 번에 반환합니다.
        프로젝트 표와 조회 합계는 승인완료(IN_PROGRESS)만 포함합니다. PM의 currentCount는 소유자·활동 중인 보조 PM 인원이며 PM TO 수정은 유지합니다.
        cells.resetQuota는 Design·Web PE·Mobile PE는 0, 그 외는 현재 TO입니다. 초기화는 프런트의 미저장 입력에 적용하며 저장은 별도 PATCH를 사용합니다.
        상단 현황 summary·filteredSummary는 PM·Design·Web PE·Mobile PE 순서의 4개 항목이며 인원이 없으면 0입니다.
        availableCount는 가입 인원이 아닌 중앙 확정 참여 인원이며 difference는 TO 합계에서 확정 인원을 뺀 값입니다.
        columns·프로젝트별 cells도 위 4개 파트 순서로 고정합니다. 과거 파트 데이터가 있어도 추가하지 않습니다. totals·filteredTotals와 행 totalQuota도 위 4개 파트만 합산합니다.
        columns.canEdit와 cells.canEdit에는 수정 가능 여부·거부 사유가 있으며 editableAfter는 null입니다.
        projects는 프로젝트명·ID순 전체 목록으로 내부 스크롤 표에 사용합니다. 숫자는 공통 JSON 규칙대로 문자열입니다.
        """)
    public ProjectQuotaManagementInfo get(
        @CurrentMember MemberPrincipal principal,
        @RequestParam Long gisuId,
        @RequestParam(required = false) Long chapterId,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) Long schoolId
    ) {
        return getProjectQuotaManagementUseCase.get(principal.getMemberId(), gisuId, chapterId, keyword, schoolId);
    }

    @PatchMapping
    @Operation(operationId = "PROJECT-QUOTAS-002", summary = "변경한 프로젝트 TO 셀 일괄 저장", description = """
        변경한 프로젝트·셀만 전달합니다. 누락된 셀·프로젝트는 유지하며 quota=0은 해당 파트의 모집 TO를 제거합니다.
        Web PE와 Mobile PE는 동시에 모집할 수 없습니다(PROJECT-0255). 기존 파트 TO 0과 새 파트 TO를 함께 전달해 전환합니다.
        PM TO도 수정할 수 있으나 실제 PM·공동 PM 인원 미만으로 줄일 수 없습니다.
        최고관리자·해당 기수 총괄단·해당 기수 지부장만 관리 범위 내에서 저장할 수 있습니다. 최초 배정·해당 파트의 각 차수 선발 기간·랜덤 매칭 기간에 수정 가능합니다.
        지원 기간·차수 사이 공백·최종 종료 후에는 수정할 수 없습니다. 기존 open-until 설정으로 기간 제한을 우회하지 않습니다.
        매칭 완료·발표 대기·현재 합격 인원을 사람별로 중복 제거한 최소 TO 미만으로 줄일 수 없습니다.
        승인완료 프로젝트의 지부·파트별 TO 합계는 중앙 확정 참여 인원을 넘을 수 없습니다.
        확정 인원 미등록은 PROJECT-0256, 합계 초과는 PROJECT-0257로 거부합니다.
        하나라도 실패하면 전체 저장을 롤백합니다. 저장 후 같은 GET을 재조회해 합계·권한을 갱신합니다.
        초기화는 프런트의 미저장 입력을 되돌리는 동작이며 별도 삭제 API를 호출하지 않습니다.
        """)
    public SaveProjectQuotaManagementResponse save(
        @CurrentMember MemberPrincipal principal,
        @Valid @RequestBody SaveProjectQuotaManagementRequest request
    ) {
        return SaveProjectQuotaManagementResponse.from(
            saveProjectQuotaManagementUseCase.save(request.toCommand(principal.getMemberId())));
    }

}
