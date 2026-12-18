package com.springx.authdemo.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
        @Schema(example = "<signed-jwt>") String accessToken,

        @Schema(example = "replace-with-the-current-refresh-token-here") String refreshToken,

        @Schema(example = "Bearer") String tokenType,

        @Schema(example = "900") long expiresIn) {

    @Override
    public String toString() {
        return "TokenResponse[redacted]";
    }
}
