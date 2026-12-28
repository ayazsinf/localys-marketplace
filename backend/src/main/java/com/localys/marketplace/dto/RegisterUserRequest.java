package com.localys.marketplace.dto;

import com.localys.marketplace.model.enums.USER_ROLE;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank
        @Size(min = 3, max = 50)
        String username,

        @NotBlank
        @Email
        String email,

        @NotBlank
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters.")
        @Pattern(
                regexp = RegisterUserRequest.PASSWORD_PATTERN,
                message = "Password must include uppercase, lowercase, number, and special character."
        )
        String password,

        USER_ROLE role
) {
    /** Also checked when a password is reset; the sign-up form shows the same rules. */
    public static final String PASSWORD_PATTERN = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$";
}
