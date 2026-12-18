package com.springx.authdemo.auth.dto;

import com.springx.authdemo.auth.PasswordPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) @Schema(example = "alice@example.com") String email,

        @NotBlank @Schema(minLength = PasswordPolicy.MIN_LENGTH, maxLength = PasswordPolicy.MAX_LENGTH, description = PasswordPolicy.REQUIREMENTS, format = "password", example = "Example-Pass9!") String password,

        @Size(max = 100) @Schema(example = "Alice") String displayName,

        @NotBlank @Size(max = 100) @Schema(example = "Asia/Singapore") String timezone

) {

    public RegisterRequest {
        if (email != null) {
            email = email.strip();
        }
        if (displayName != null) {
            displayName = displayName.strip();
        }
    }

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
