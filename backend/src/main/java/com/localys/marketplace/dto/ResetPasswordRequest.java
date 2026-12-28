package com.localys.marketplace.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank
        String token,

        @NotBlank
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters.")
        @Pattern(
                regexp = RegisterUserRequest.PASSWORD_PATTERN,
                message = "Password must include uppercase, lowercase, number, and special character."
        )
        String password
) {
}
