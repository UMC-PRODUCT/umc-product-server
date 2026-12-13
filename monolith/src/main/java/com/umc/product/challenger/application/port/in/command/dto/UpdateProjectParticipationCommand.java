package com.umc.product.challenger.application.port.in.command.dto;

public record UpdateProjectParticipationCommand(Long challengerId, boolean excluded) {
}
