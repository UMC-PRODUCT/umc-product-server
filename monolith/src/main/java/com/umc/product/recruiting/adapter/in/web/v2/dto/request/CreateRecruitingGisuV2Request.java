package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.time.Instant;

import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateRecruitingGisuV2Request(
    @NotNull @Positive Long generation,
    @NotNull Instant startAt,
    @NotNull Instant endAt
) {
    public CreateGisuCommand toCommand() {
        return CreateGisuCommand.builder().generation(generation).startAt(startAt).endAt(endAt).build();
    }
}
