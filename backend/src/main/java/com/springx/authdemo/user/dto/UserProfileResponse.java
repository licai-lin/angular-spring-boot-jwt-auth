package com.springx.authdemo.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.springx.authdemo.user.entity.User;

public record UserProfileResponse(
        @Schema(example = "100") Long id,
        @Schema(example = "alice@example.com") String email,
        @Schema(example = "Alice") String displayName,
        @Schema(example = "Asia/Singapore") String timezone) {

    public static UserProfileResponse from(User user) {
        return new UserProfileResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getTimezone());
    }
}
