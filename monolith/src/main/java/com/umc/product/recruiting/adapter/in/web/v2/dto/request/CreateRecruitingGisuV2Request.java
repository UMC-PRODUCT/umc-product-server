package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.time.Instant;
import java.util.List;

import com.umc.product.organization.application.port.in.command.dto.CreateGisuCommand;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateRecruitingGisuV2Request(
    @NotNull @Positive Long generation,
    @NotNull Instant startAt,
    @NotNull Instant endAt,
    List<@NotNull @Valid PartRequest> parts
) {
    public record PartRequest(@NotBlank String name) {
    }

    public List<String> partNames() {
        return parts == null ? List.of() : parts.stream().map(PartRequest::name).toList();
    }

    public CreateGisuCommand toCommand() {
        return CreateGisuCommand.builder().generation(generation).startAt(startAt).endAt(endAt).build();
    }
}
