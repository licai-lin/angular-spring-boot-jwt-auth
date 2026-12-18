package com.springx.authdemo.user.controller;
import com.springx.authdemo.common.config.ApiVersions;
import com.springx.authdemo.user.dto.UpdateProfileRequest;
import com.springx.authdemo.user.dto.UserProfileResponse;
import com.springx.authdemo.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/users/me", version = ApiVersions.V1)
@Tag(name = "Users")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @Operation(summary = "Read your profile")
    public ResponseEntity<UserProfileResponse> profile(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(users.profile(Long.valueOf(jwt.getSubject())));
    }

    @PatchMapping
    @Operation(summary = "Update supplied fields. Set displayName to null to clear it")
    public ResponseEntity<UserProfileResponse> update(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(users.update(Long.valueOf(jwt.getSubject()), request));
    }
}
