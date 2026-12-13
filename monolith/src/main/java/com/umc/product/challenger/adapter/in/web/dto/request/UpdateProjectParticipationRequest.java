package com.umc.product.challenger.adapter.in.web.dto.request;

import com.umc.product.challenger.application.port.in.command.dto.UpdateProjectParticipationCommand;

import jakarta.validation.constraints.NotNull;

public record UpdateProjectParticipationRequest(@NotNull Boolean excluded) {
    public UpdateProjectParticipationCommand toCommand(Long challengerId) {
        return new UpdateProjectParticipationCommand(challengerId, excluded);
    }
}
