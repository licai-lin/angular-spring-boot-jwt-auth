package com.springx.authdemo.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

public record LoginRequest(

        @NotBlank @Email @Size(max = 255) @Schema(example = "alice@example.com") String email,

        @NotBlank @Schema(example = "Example-Pass9!") String password) {

    public LoginRequest {
        if (email != null) {
            email = email.strip();
        }
    }

    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
