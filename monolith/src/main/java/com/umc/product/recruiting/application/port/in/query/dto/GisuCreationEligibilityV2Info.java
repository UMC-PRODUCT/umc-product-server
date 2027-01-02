package com.umc.product.recruiting.application.port.in.query.dto;

import java.time.Instant;

public record GisuCreationEligibilityV2Info(boolean canCreate, Instant creatableAt) {
}
