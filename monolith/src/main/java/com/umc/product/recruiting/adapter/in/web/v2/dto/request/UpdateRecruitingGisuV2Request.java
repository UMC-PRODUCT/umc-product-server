package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.time.Instant;

import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;

import jakarta.validation.constraints.Positive;

public record UpdateRecruitingGisuV2Request(
    @Positive Long generation,
    Instant startAt,
    Instant endAt
) {
    public ReviseGisuCommand toCommand() {
        return new ReviseGisuCommand(generation, startAt, endAt);
    }
}
