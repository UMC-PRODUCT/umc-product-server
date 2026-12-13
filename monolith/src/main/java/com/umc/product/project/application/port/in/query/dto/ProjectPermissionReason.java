package com.umc.product.project.application.port.in.query.dto;

import lombok.Getter;

@Getter
public enum ProjectPermissionReason {
    APPLICATION_PERIOD_IN_PROGRESS("지원기간에는 프로젝트를 삭제할 수 없습니다."),
    PROJECT_UPDATE_DURING_APPLICATION_PERIOD("지원기간에는 프로젝트 정보를 수정할 수 없습니다."),
    PART_QUOTA_MATCHING_IN_PROGRESS("지원 기간 또는 TO 수정 가능 기간 밖에서는 TO를 수정할 수 없습니다."),
    PART_QUOTA_MATCHING_SCHEDULE_INCOMPLETE("매칭이 시작되었으나 3차 일정이 없어 TO 수정 재개 시점을 확인할 수 없습니다."),
    PROJECT_NOT_FOUND("프로젝트를 찾을 수 없습니다."),
    PERMISSION_DENIED("권한이 없습니다."),
    INVALID_PROJECT_STATUS("현재 상태에서는 이 작업을 수행할 수 없습니다."),
    PROJECT_INFO_REQUIRED("프로젝트 기본 정보가 필요합니다."),
    APPLICATION_FORM_NOT_FOUND("지원 폼이 필요합니다."),
    APPLICATION_FORM_ALREADY_EXISTS("이미 지원 폼이 존재합니다."),
    PART_QUOTA_REQUIRED("파트별 정원이 필요합니다."),
    ACTIVE_MATCHING_ROUND_EXISTS("진행 중인 매칭 차수가 있어 지원 폼을 수정할 수 없습니다."),
    PROJECT_APPLICATION_SELF_APPLY_NOT_ALLOWED("내가 운영하는 프로젝트에는 지원할 수 없습니다."),
    PROJECT_APPLICATION_MEMBER_ALREADY_IN_TEAM("이미 해당 기수에서 팀에 소속되어 있습니다."),
    PROJECT_APPLICATION_PART_NOT_ALLOWED("본인 파트 모집 정원이 존재하지 않습니다."),
    PROJECT_PARTICIPATION_EXCLUDED("해당 기수 프로젝트 참여자가 아닙니다."),
    MATCHING_ROUND_NOT_OPEN("지원 가능한 매칭 차수가 열려 있지 않습니다."),
    CHAPTER_MISMATCH("내 매칭 지부의 프로젝트가 아닙니다."),
    NOT_PROJECT_GISU_CHALLENGER("해당 프로젝트 기수의 지원 가능한 챌린저가 아닙니다."),
    NOT_IMPLEMENTED("아직 지원하지 않는 기능입니다."),
    PROJECT_MANUAL_MATCHING_NOT_ALLOWED_IN_PERIOD("현재는 팀원 수동 배정·해제를 처리할 수 없는 기간입니다.");

    private final String message;

    ProjectPermissionReason(String message) {
        this.message = message;
    }
}
