package com.umc.product.test.adapter.in.web.dto;

import com.umc.product.test.application.port.in.command.dto.SeedRecruitingSubmitCommand;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SeedRecruitingSubmitRequest(
    @Schema(description = "공고 학교에 만들 지원자 회원 수. 생략하면 300", example = "600")
    @Min(1) @Max(5000) Integer memberCount,
    @Schema(description = "시드가 끝나는 시각부터 서류 마감까지 남길 초. 생략하면 120", example = "120")
    @Min(10) @Max(86_400) Long deadlineSeconds,
    @Schema(description = "서류 접수를 시드 시각보다 몇 초 전에 시작한 것으로 둘지. 생략하면 3600", example = "3600")
    @Min(1) @Max(86_400) Long openedSecondsBefore
) {

    private static final int DEFAULT_MEMBER_COUNT = 300;
    private static final long DEFAULT_DEADLINE_SECONDS = 120;
    private static final long DEFAULT_OPENED_SECONDS_BEFORE = 3600;

    public SeedRecruitingSubmitCommand toCommand() {
        return SeedRecruitingSubmitCommand.of(
            memberCount == null ? DEFAULT_MEMBER_COUNT : memberCount,
            deadlineSeconds == null ? DEFAULT_DEADLINE_SECONDS : deadlineSeconds,
            openedSecondsBefore == null ? DEFAULT_OPENED_SECONDS_BEFORE : openedSecondsBefore
        );
    }
}
