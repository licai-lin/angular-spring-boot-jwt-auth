package com.springx.authdemo.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public class UpdateProfileRequest {

    @Size(max = 100)
    @Schema(example = "Alice Tan")
    private String displayName;

    @Size(max = 100)
    @Schema(example = "Asia/Singapore")
    private String timezone;

    private boolean displayNameProvided;
    private boolean timezoneProvided;

    public void setDisplayName(String displayName) {
        this.displayNameProvided = true;
        this.displayName = displayName == null ? null : displayName.strip();
    }

    public void setTimezone(String timezone) {
        this.timezoneProvided = true;
        this.timezone = timezone;
    }

    public boolean hasDisplayName() {
        return displayNameProvided;
    }

    public boolean hasTimezone() {
        return timezoneProvided;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTimezone() {
        return timezone;
    }
}
