package com.umc.product.organization.application.port.in.command.dto;

import java.time.Instant;

public record ReviseGisuCommand(Long generation, Instant startAt, Instant endAt,
                                Instant recruitingStartAt, Instant recruitingEndAt) {
    public ReviseGisuCommand(Long generation, Instant startAt, Instant endAt) {
        this(generation, startAt, endAt, null, null);
    }
}
