package com.springx.authdemo.auth.dto;

import com.springx.authdemo.auth.PasswordPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ResetPasswordRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "Invalid or expired reset link.") String token,

        @NotBlank @Schema(minLength = PasswordPolicy.MIN_LENGTH, maxLength = PasswordPolicy.MAX_LENGTH, description = PasswordPolicy.REQUIREMENTS, format = "password", example = "Example-Pass9!") String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[redacted]";
    }
}
