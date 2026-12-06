package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.util.List;

import com.umc.product.recruiting.application.port.in.command.dto.SaveRecruitingQuotaV2Command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

@Schema(description = "TO 일괄 저장 요청")
public record RecruitingQuotaSaveV2Request(
    @Schema(description = "현재 revision 값. 이 기수에 TO가 한 번도 저장된 적 없으면 null")
    String revision,

    @NotEmpty @Valid List<SchoolQuotaEntry> schools
) {

    @Schema(description = "학교별 TO 입력")
    public record SchoolQuotaEntry(
        @NotNull Long schoolId,
        @NotNull @Min(0) Integer plan,
        @NotNull @Min(0) Integer design,
        @NotNull @Min(0) Integer webPe,
        @NotNull @Min(0) Integer mobilePe
    ) {}

    public SaveRecruitingQuotaV2Command toCommand(Long gisuId, Long requesterMemberId) {
        return new SaveRecruitingQuotaV2Command(
            gisuId,
            revision,
            schools.stream()
                .map(s -> new SaveRecruitingQuotaV2Command.SchoolQuotaEntry(
                    s.schoolId(), s.plan(), s.design(), s.webPe(), s.mobilePe()
                ))
                .toList(),
            requesterMemberId
        );
    }
}
