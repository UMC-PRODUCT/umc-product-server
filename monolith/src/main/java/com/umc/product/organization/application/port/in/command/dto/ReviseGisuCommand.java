package com.umc.product.organization.application.port.in.command.dto;

import java.time.Instant;

public record ReviseGisuCommand(Long generation, Instant startAt, Instant endAt) {
}
