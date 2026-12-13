package com.umc.product.feedback.domain.exception;

import org.springframework.http.HttpStatus;

import com.umc.product.global.response.code.BaseCode;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum FeedbackErrorCode implements BaseCode {

    // UserFeedback
    USER_FEEDBACK_TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, "FEEDBACK-0001", "피드백 양식을 찾을 수 없어요. 양식을 다시 선택해주세요."),
    USER_FEEDBACK_TEMPLATE_ALREADY_ACTIVE(HttpStatus.CONFLICT, "FEEDBACK-0002", "이미 공개 중이거나 공개 예정인 피드백 양식이 있어요."),
    INVALID_USER_FEEDBACK_FORM_STRUCTURE(HttpStatus.BAD_REQUEST, "FEEDBACK-0003", "피드백 양식의 문항 구조를 확인해주세요."),
    USER_FEEDBACK_TEMPLATE_HAS_RESPONSES(HttpStatus.CONFLICT, "FEEDBACK-0004", "응답이 있는 만족도 조사는 삭제할 수 없어요."),

    ;

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
