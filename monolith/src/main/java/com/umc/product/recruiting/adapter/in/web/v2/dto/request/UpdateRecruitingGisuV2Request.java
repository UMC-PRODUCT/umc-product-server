package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import java.time.Instant;
import java.util.List;

import com.umc.product.organization.application.port.in.command.dto.ReviseGisuCommand;
import com.umc.product.recruiting.application.port.in.command.dto.EditRecruitingActivityPartCommand;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateRecruitingGisuV2Request(
    @Positive Long generation,
    Instant startAt,
    Instant endAt,
    Instant recruitingStartAt,
    Instant recruitingEndAt,
    List<@NotNull @Valid PartRequest> parts,
    List<@NotNull @Positive Long> deletePartIds
) {
    public UpdateRecruitingGisuV2Request {
        deletePartIds = deletePartIds == null ? List.of() : deletePartIds;
    }

    public record PartRequest(@Positive Long partId, @NotNull String name) {

        EditRecruitingActivityPartCommand toCommand() {
            return new EditRecruitingActivityPartCommand(partId, name);
        }
    }

    public List<EditRecruitingActivityPartCommand> partChanges() {
        return parts == null ? List.of() : parts.stream().map(PartRequest::toCommand).toList();
    }

    public ReviseGisuCommand toCommand() {
        return new ReviseGisuCommand(generation, startAt, endAt, recruitingStartAt, recruitingEndAt);
    }
}
