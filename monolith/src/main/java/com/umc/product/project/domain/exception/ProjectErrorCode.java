package com.umc.product.project.domain.exception;

import org.springframework.http.HttpStatus;

import com.umc.product.global.response.code.BaseCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ProjectErrorCode implements BaseCode {

    // Project
    PROJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0001", "프로젝트를 찾을 수 없어요. 선택한 프로젝트를 확인해주세요."),
    ALREADY_COMPLETED_PROJECT(HttpStatus.BAD_REQUEST, "PROJECT-0002", "이미 완료된 프로젝트예요. 프로젝트 상태를 확인해주세요."),
    PROJECT_ABORT_UNAVAILABLE(HttpStatus.BAD_REQUEST, "PROJECT-0003", "이 프로젝트는 중단할 수 없어요. 프로젝트 상태를 확인해주세요."),

    // ProjectApplication
    APPLICATION_NOT_SUBMITTED(HttpStatus.BAD_REQUEST, "PROJECT-0004", "제출된 지원서에서만 할 수 있는 작업이에요. 지원서 상태를 확인해주세요."),
    APPLICATION_SUBMIT_NOT_AVAILABLE(HttpStatus.BAD_REQUEST, "PROJECT-0005", "이미 제출했거나 평가가 끝난 지원서예요. 지원서 상태를 확인해주세요."),
    APPLICATION_DRAFT_NOT_EXPOSABLE(HttpStatus.INTERNAL_SERVER_ERROR, "PROJECT-0019",
        "임시저장 지원서를 운영진 응답으로 보여줄 수 없어요. 관리자에게 문의해주세요."),
    APPLICATION_DRAFT_FILTER_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "PROJECT-0020",
        "운영진 지원자 목록에서는 임시저장 상태를 필터로 사용할 수 없어요. 다른 상태를 선택해주세요."),
    PROJECT_APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0021", "지원서를 찾을 수 없어요. 선택한 지원서를 확인해주세요."),

    // ProjectApplicationForm
    APPLICATION_FORM_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0006", "프로젝트 지원 폼을 찾을 수 없어요. 선택한 프로젝트를 확인해주세요."),
    APPLICATION_FORM_ACCESS_NOT_ALLOWED(HttpStatus.FORBIDDEN, "PROJECT-0007",
        "이 지원 폼 섹션에 접근할 권한이 없어요. 필요한 권한이 있다면 운영진에게 문의해주세요."),
    APPLICATION_FORM_POLICY_PARTS_EMPTY(HttpStatus.BAD_REQUEST, "PROJECT-0013", "파트 섹션에는 파트를 1개 이상 선택해주세요."),
    APPLICATION_FORM_INVALID_SECTION_ID(HttpStatus.BAD_REQUEST, "PROJECT-0014", "현재 폼에 없는 섹션이에요. 섹션을 다시 선택해주세요."),
    APPLICATION_FORM_INVALID_QUESTION_ID(HttpStatus.BAD_REQUEST, "PROJECT-0015", "해당 섹션에 없는 질문이에요. 질문을 다시 선택해주세요."),
    APPLICATION_FORM_INVALID_OPTION_ID(HttpStatus.BAD_REQUEST, "PROJECT-0016", "해당 질문에 없는 선택지예요. 선택지를 다시 선택해주세요."),
    APPLICATION_FORM_OPTIONS_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "PROJECT-0017", "선택형 질문에만 선택지를 추가할 수 있어요. 질문 유형을 확인해주세요."),
    APPLICATION_FORM_SECTION_HAS_ANSWERS(HttpStatus.CONFLICT, "PROJECT-0026",
        "이미 답변한 지원자가 있는 섹션이에요. 삭제하면 답변도 함께 지워지니 삭제 확인을 보내주세요."),
    APPLICATION_FORM_OPTIONS_REQUIRED(HttpStatus.BAD_REQUEST, "PROJECT-0018", "선택형 질문에는 선택지가 1개 이상 필요해요. 선택지를 추가해주세요."),

    // Project Draft flow (PROJECT-101, 102, 107)
    PROJECT_DRAFT_ALREADY_IN_PROGRESS(HttpStatus.CONFLICT, "PROJECT-0008", "작성 중인 프로젝트가 있어 새로 시작할 수 없어요. 기존 초안을 먼저 확인해주세요."),
    PROJECT_INVALID_STATE(HttpStatus.BAD_REQUEST, "PROJECT-0009", "현재 상태에서는 할 수 없는 작업이에요. 프로젝트 상태를 확인해주세요."),
    PROJECT_OWNER_NOT_PLAN_CHALLENGER(HttpStatus.BAD_REQUEST, "PROJECT-0010", "프로젝트 PO는 PLAN 파트 챌린저만 맡을 수 있어요. PO 정보를 확인해주세요."),
    PROJECT_SUBMIT_VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "PROJECT-0011", "제출에 필요한 정보가 부족해요. 필수 항목을 확인해주세요."),
    PROJECT_ACCESS_DENIED(HttpStatus.FORBIDDEN, "PROJECT-0012",
        "이 프로젝트에 접근할 권한이 없어요. 필요한 권한이 있다면 운영진에게 문의해주세요."),
    PROJECT_DELETE_NOT_ALLOWED_IN_STATUS(HttpStatus.CONFLICT, "PROJECT-0022",
        "프로젝트는 DRAFT 또는 PENDING_REVIEW 상태에서만 삭제할 수 있어요. 상태를 확인해주세요."),
    PROJECT_DELETE_DURING_APPLICATION_PERIOD(HttpStatus.CONFLICT, "PROJECT-0024",
        "지원기간에는 프로젝트를 삭제할 수 없어요. 지원기간이 끝난 뒤 다시 시도해주세요."),
    PROJECT_UPDATE_DURING_APPLICATION_PERIOD(HttpStatus.CONFLICT, "PROJECT-0025",
        "지원기간에는 프로젝트 정보를 수정할 수 없어요. 지원기간이 끝난 뒤 다시 시도해주세요."),
    PROJECT_ABORT_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "PROJECT-0023", "프로젝트 중단 사유를 입력해주세요."),

    // ProjectMember (PROJECT-003/004/005)
    PROJECT_MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0100", "프로젝트 멤버를 찾을 수 없어요. 멤버 목록을 확인해주세요."),
    PROJECT_MEMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "PROJECT-0101", "이미 이 프로젝트의 멤버예요. 멤버 목록을 확인해주세요."),
    PROJECT_MAIN_PM_REMOVAL_REQUIRES_TRANSFER(HttpStatus.BAD_REQUEST, "PROJECT-0102", "메인 PM은 팀원 제거가 아니라 소유권 양도로 변경해주세요."),
    PROJECT_MANUAL_MATCHING_NOT_ALLOWED_IN_PERIOD(HttpStatus.CONFLICT, "PROJECT-0103", "현재는 팀원 수동 배정·해제를 처리할 수 없는 기간이에요."),
    PROJECT_MEMBER_ADJUSTMENT_CONFLICT(HttpStatus.CONFLICT, "PROJECT-0104",
        "현재 상태에서는 요청한 팀원 조정을 처리할 수 없어요."),
    PROJECT_MEMBER_STATUS_CHANGE_NOT_ALLOWED(HttpStatus.CONFLICT, "PROJECT-0105",
        "현재 멤버 상태에서는 요청한 상태로 변경할 수 없어요."),
    PROJECT_MANUAL_MATCHING_QUOTA_EXCEEDED(HttpStatus.CONFLICT, "PROJECT-0106",
        "해당 파트의 TO가 가득 차 수동 배정할 수 없어요."),
    PROJECT_MANUAL_MATCHING_QUOTA_RESERVED_BY_APPROVAL(HttpStatus.CONFLICT, "PROJECT-0107",
        "아직 팀원으로 반영되지 않은 합격자를 포함하면 해당 파트의 TO가 가득 차 수동 배정할 수 없어요. 합격 내역을 확인해주세요."),

    // ProjectPartQuota / Publish (PROJECT-105/108)
    PROJECT_PART_QUOTA_INVALID(HttpStatus.BAD_REQUEST, "PROJECT-0200", "파트 정원은 1명 이상으로 입력해주세요."),
    PROJECT_PART_QUOTA_REQUIRED(HttpStatus.BAD_REQUEST, "PROJECT-0202", "프로젝트를 공개하려면 파트별 정원을 1개 이상 등록해주세요."),
    PROJECT_PART_QUOTA_DUPLICATE(HttpStatus.BAD_REQUEST, "PROJECT-0203", "동일한 파트가 중복됐어요. 파트별 정원을 확인해주세요."),

    PROJECT_PART_QUOTA_MATCHING_LOCKED(HttpStatus.CONFLICT, "PROJECT-0250",
        "지원 기간 또는 TO 수정 가능 기간 밖에서는 TO를 수정할 수 없어요."),
    PROJECT_PART_QUOTA_BELOW_ASSIGNED(HttpStatus.CONFLICT, "PROJECT-0252",
        "매칭 완료 인원과 현재 차수 합격 처리 인원의 합계보다 TO를 적게 설정할 수 없어요. 필요 시 매칭 또는 합격 처리를 취소한 후 다시 시도해 주세요."),
    PROJECT_PART_QUOTA_READ_ONLY(HttpStatus.BAD_REQUEST, "PROJECT-0253",
        "이 파트는 TO를 직접 수정할 수 없어요."),
    PROJECT_PART_QUOTA_INVALID_REQUEST(HttpStatus.BAD_REQUEST, "PROJECT-0254",
        "TO 수정 대상이나 입력값이 올바르지 않아요. 중복 항목과 지부·프로젝트를 확인해주세요."),

    PROJECT_MATCHING_POPULATION_NOT_CONFIGURED(HttpStatus.CONFLICT, "PROJECT-0256",
        "중앙 확정 참여 인원이 등록되지 않았어요. BE에 등록을 요청해주세요."),
    PROJECT_PART_QUOTA_CAPACITY_EXCEEDED(HttpStatus.CONFLICT, "PROJECT-0257",
        "지부·파트별 TO 합계는 중앙 확정 참여 인원을 초과할 수 없어요."),

    PROJECT_DEVELOPER_PART_QUOTA_CONFLICT(HttpStatus.BAD_REQUEST, "PROJECT-0255",
        "Web PE와 Mobile PE는 동시에 모집할 수 없어요. 기존 파트 TO를 0명으로 변경한 뒤 다른 파트를 설정해주세요."),

    // ProjectMatchingRound
    PROJECT_MATCHING_ROUND_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0300", "매칭 차수를 찾을 수 없어요. 선택한 차수를 확인해주세요."),
    PROJECT_MATCHING_ROUND_INVALID_PERIOD(HttpStatus.BAD_REQUEST, "PROJECT-0301",
        "1~3차는 시작 < 종료 < 결정 마감, 랜덤 매칭은 시작 < 종료 = 결정 마감이며, 발표는 결정 마감으로부터 최소 5분 이후로 입력해주세요."),
    PROJECT_MATCHING_ROUND_PERIOD_OVERLAPPED(HttpStatus.CONFLICT, "PROJECT-0302",
        "같은 지부의 다른 매칭 차수와 기간이 겹쳐요. 기간을 다시 선택해주세요."),
    PROJECT_MATCHING_ROUND_ACCESS_DENIED(HttpStatus.FORBIDDEN, "PROJECT-0303",
        "이 매칭 차수를 관리할 권한이 없어요. 필요한 권한이 있다면 운영진에게 문의해주세요."),
    PROJECT_MATCHING_ROUND_DELETE_CONFLICT(HttpStatus.CONFLICT, "PROJECT-0304",
        "연결된 지원서가 있는 매칭 차수는 삭제할 수 없어요. 지원서를 먼저 확인해주세요."),
    PROJECT_MATCHING_ROUND_TIME_REQUIRES_CHAPTER(HttpStatus.BAD_REQUEST, "PROJECT-0305",
        "시간 기준으로 조회하려면 지부를 함께 선택해주세요."),
    PROJECT_MATCHING_ROUND_LOCKED(HttpStatus.BAD_REQUEST, "PROJECT-0306",
        "결정 마감이 지났거나 자동 선발이 완료되어 요청한 변경 또는 삭제를 할 수 없어요."),
    PROJECT_MATCHING_ROUND_NOT_ENDED(HttpStatus.BAD_REQUEST, "PROJECT-0310",
        "아직 지원 기간이 끝나지 않아 결정을 변경할 수 없어요. 지원 종료 시각을 확인해주세요."),
    PROJECT_MATCHING_ROUND_APPLICANTS_NOT_VIEWABLE(HttpStatus.BAD_REQUEST, "PROJECT-0311",
        "아직 지원 기간이 끝나지 않아 지원서를 조회할 수 없어요. 지원 종료 시각을 확인해주세요."),
    PROJECT_MATCHING_ROUND_NOT_FINALIZABLE(HttpStatus.BAD_REQUEST, "PROJECT-0307",
        "아직 자동 선발·배정을 실행할 수 없어요. 1~3차는 PM 결정 마감 이후, 랜덤 매칭은 같은 유형의 3차 결과 공개 완료 후 실행할 수 있어요."),
    PROJECT_MATCHING_ROUND_POLICY_NOT_FOUND(HttpStatus.INTERNAL_SERVER_ERROR, "PROJECT-0308",
        "이 매칭 종류의 자동 선발 정책을 찾지 못했어요. 관리자에게 문의해주세요."),
    PROJECT_MATCHING_ROUND_PHASE_SEQUENCE_INVALID(HttpStatus.CONFLICT, "PROJECT-0309",
        "매칭 차수가 중복되거나 일정 순서가 맞지 않아요. 차수별 시작·결정 마감·발표 시각을 확인해주세요."),
    PROJECT_MATCHING_ROUND_NOT_PUBLISHABLE(HttpStatus.CONFLICT, "PROJECT-0312",
        "자동 선발 완료 후 결과 발표 시각부터 공개할 수 있어요."),
    PROJECT_MATCHING_DUPLICATE_APPROVAL(HttpStatus.CONFLICT, "PROJECT-0313",
        "지원자의 합격 내역이 중복되어 자동 선발을 진행할 수 없어요. 합격 내역을 확인해주세요."),
    PROJECT_MATCHING_ROUND_ALREADY_STARTED(HttpStatus.BAD_REQUEST, "PROJECT-0314",
        "1차 매칭이 시작되어 차수를 등록·수정·삭제할 수 없어요."),

    // ProjectApplication (APPLY-001/002/003)
    PROJECT_DRAFT_APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0204", "작성 중인 지원서를 찾을 수 없어요. 지원서 목록을 확인해주세요."),
    PROJECT_APPLICATION_PART_NOT_ALLOWED(HttpStatus.FORBIDDEN, "PROJECT-0205", "이 프로젝트에 지원할 수 있는 파트가 아니에요. 지원 가능한 파트를 확인해주세요."),
    PROJECT_APPLICATION_MEMBER_ALREADY_IN_TEAM(HttpStatus.CONFLICT, "PROJECT-0206", "이미 해당 기수에 소속된 팀이 있어 지원할 수 없어요. 팀 정보를 확인해주세요."),
    PROJECT_APPLICATION_DUPLICATE_SUBMISSION(HttpStatus.CONFLICT, "PROJECT-0207", "동일한 매칭 차수에 이미 제출한 지원서가 있어요. 기존 지원서를 확인해주세요."),
    PROJECT_APPLICATION_ROUND_NOT_OPEN(HttpStatus.BAD_REQUEST, "PROJECT-0208", "현재는 해당 매칭 차수의 지원 기간이 아니에요. 지원 기간을 확인해주세요."),
    PROJECT_APPLICATION_ROUND_TYPE_MISMATCH(HttpStatus.BAD_REQUEST, "PROJECT-0209", "선택한 매칭 차수가 내 파트와 맞지 않아요. 매칭 차수를 다시 선택해주세요."),
    PROJECT_APPLICATION_ALREADY_EXISTS(HttpStatus.CONFLICT, "PROJECT-0210", "이미 작성 중인 지원서가 있어요. 기존 지원서를 이어서 작성해주세요."),
    PROJECT_APPLICATION_SELF_APPLY_NOT_ALLOWED(HttpStatus.FORBIDDEN, "PROJECT-0211", "내가 운영하는 프로젝트에는 지원할 수 없어요. 다른 프로젝트를 선택해주세요."),
    PROJECT_APPLICATION_DECISION_INVALID_TRANSITION(HttpStatus.BAD_REQUEST, "PROJECT-0212",
        "현재 상태에서는 합격 여부를 변경할 수 없어요. 지원서 상태를 확인해주세요."),
    PROJECT_APPLICATION_QUOTA_EXCEEDED(HttpStatus.CONFLICT, "PROJECT-0213",
        "해당 파트의 남은 자리를 초과해 합격 처리할 수 없어요. 파트 정원을 확인해주세요."),
    PROJECT_APPLICATION_CANCEL_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "PROJECT-0214", "이미 종결된 지원서는 철회할 수 없어요. 지원서 상태를 확인해주세요."),
    PROJECT_APPLICATION_CANCEL_ROUND_CLOSED(HttpStatus.BAD_REQUEST, "PROJECT-0215", "매칭 차수가 종료되어 지원서를 철회할 수 없어요. 차수 기간을 확인해주세요."),
    PROJECT_APPLICATION_CHAPTER_MISMATCH(HttpStatus.FORBIDDEN, "PROJECT-0217",
        "내 매칭 지부의 프로젝트에만 지원할 수 있어요. 프로젝트의 지부를 확인해주세요."),
    PROJECT_APPLICATION_ROUND_CHAPTER_MISMATCH(HttpStatus.BAD_REQUEST, "PROJECT-0218",
        "선택한 매칭 차수가 프로젝트 지부의 차수가 아니에요. 매칭 차수를 다시 선택해주세요."),
    PROJECT_APPLICATION_APPROVAL_CONFLICT(HttpStatus.CONFLICT, "PROJECT-0219",
        "이미 팀에 배정되었거나 다른 합격 내역이 있어 합격 처리할 수 없어요."),
    PROJECT_APPLICATION_PARTICIPATION_EXCLUDED(HttpStatus.FORBIDDEN, "PROJECT-0220",
        "해당 기수의 프로젝트 참여자가 아니에요."),

    // ProjectMatchingChapterTransfer
    CHAPTER_TRANSFER_NOT_FOUND(HttpStatus.NOT_FOUND, "PROJECT-0400", "매칭 지부 이동 기록을 찾을 수 없어요. 선택한 기록을 확인해주세요."),
    CHAPTER_TRANSFER_ACCESS_DENIED(HttpStatus.FORBIDDEN, "PROJECT-0401",
        "매칭 지부 이동을 처리할 권한이 없어요. 원지부 또는 이동지부의 지부장이나 총괄단만 처리할 수 있어요."),
    CHAPTER_TRANSFER_PART_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "PROJECT-0402",
        "파트가 없는 챌린저는 매칭 지부를 이동할 수 없어요."),
    CHAPTER_TRANSFER_SAME_CHAPTER(HttpStatus.BAD_REQUEST, "PROJECT-0403", "현재 매칭 지부와 같은 지부로는 이동할 수 없어요. 이동할 지부를 확인해주세요."),
    CHAPTER_TRANSFER_CHAPTER_NOT_IN_GISU(HttpStatus.BAD_REQUEST, "PROJECT-0404", "해당 기수의 지부가 아니에요. 이동할 지부를 확인해주세요."),
    CHAPTER_TRANSFER_ALREADY_ACTIVE(HttpStatus.CONFLICT, "PROJECT-0405",
        "이미 매칭 지부를 이동한 챌린저예요. 기존 이동을 해제한 뒤 다시 등록해주세요."),
    CHAPTER_TRANSFER_ALREADY_MATCHED(HttpStatus.CONFLICT, "PROJECT-0406",
        "이미 팀에 소속됐거나 PM을 맡았거나 합격한 지원서가 있어 매칭 지부를 바꿀 수 없어요."),
    CHAPTER_TRANSFER_ALREADY_RELEASED(HttpStatus.CONFLICT, "PROJECT-0407", "이미 해제된 매칭 지부 이동이에요."),
    CHAPTER_TRANSFER_DUPLICATE_TARGET(HttpStatus.BAD_REQUEST, "PROJECT-0408", "같은 챌린저가 요청에 중복으로 들어 있어요. 요청 목록을 확인해주세요."),
    CHAPTER_TRANSFER_ORIGIN_NOT_FOUND(HttpStatus.CONFLICT, "PROJECT-0409",
        "챌린저의 원래 지부를 확인할 수 없어요. 학교의 지부 배정을 확인해주세요."),

    // ProjectStatistics
    PROJECT_STATISTICS_INVALID_TARGET(HttpStatus.BAD_REQUEST, "PROJECT-0500",
        "통계를 조회할 프로젝트 ID를 올바르게 입력해주세요."),
    PROJECT_STATISTICS_SCOPE_MISMATCH(HttpStatus.BAD_REQUEST, "PROJECT-0501",
        "프로젝트 통계는 같은 기수·지부의 프로젝트끼리만 조회할 수 있어요."),

    ;

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
