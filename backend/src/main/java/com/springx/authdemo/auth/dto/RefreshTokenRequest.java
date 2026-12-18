package com.springx.authdemo.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RefreshTokenRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") @Schema(example = "replace-with-the-current-refresh-token-here") String refreshToken) {

    @Override
    public String toString() {
        return "RefreshTokenRequest[redacted]";
    }
}
