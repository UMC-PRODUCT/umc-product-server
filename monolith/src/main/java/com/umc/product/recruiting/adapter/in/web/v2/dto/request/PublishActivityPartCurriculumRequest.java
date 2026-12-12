package com.umc.product.recruiting.adapter.in.web.v2.dto.request;

import jakarta.validation.constraints.NotBlank;

public record PublishActivityPartCurriculumRequest(@NotBlank String revision) {
}
