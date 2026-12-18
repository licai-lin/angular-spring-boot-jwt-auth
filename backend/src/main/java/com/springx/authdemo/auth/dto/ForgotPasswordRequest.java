package com.springx.authdemo.auth.dto;

import jakarta.validation.constraints.*;

public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = 255) String email) {

    public ForgotPasswordRequest {
        if (email != null) {
            email = email.strip();
        }
    }

    @Override
    public String toString() {
        return "ForgotPasswordRequest[redacted]";
    }
}
