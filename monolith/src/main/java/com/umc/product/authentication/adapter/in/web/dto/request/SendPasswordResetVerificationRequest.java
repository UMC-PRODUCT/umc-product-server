package com.umc.product.authentication.adapter.in.web.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendPasswordResetVerificationRequest(
    @NotBlank @Size(max = 30) String name,
    @NotBlank @Email @Size(max = 100) String email
) {
}
