package com.springx.authdemo.auth.controller;

import com.springx.authdemo.auth.dto.*;
import com.springx.authdemo.auth.service.AuthService;
import com.springx.authdemo.common.config.ApiVersions;
import com.springx.authdemo.user.dto.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * Handles requests under /api/{version}/auth and passes the account and session
 * work to AuthService. For example, POST /api/v1/auth/login calls loginV1.
 *
 * <p>Spring uses {@code @RequestBody} to turn the app's JSON into a Java object.
 * With {@code @Valid}, Spring rejects input such as a blank login password
 * before the controller calls the service.
 */
@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    /**
     * Creates an account when someone signs up. A 201 Created response includes
     * the user's profile. The app still needs to call login to get tokens.
     */
    @PostMapping(value = "/register", version = ApiVersions.V1)
    @Operation(summary = "Create an account, then log in separately")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<UserProfileResponse> register(@Valid @RequestBody RegisterRequest request,
                                                        HttpServletRequest http) {
        // Pass the IP address seen by the server so the service can limit repeated
        // sign-ups from one address. Login and refresh use the same approach.
        return ResponseEntity.status(HttpStatus.CREATED).body(auth.register(request, http.getRemoteAddr()));
    }

    /**
     * After the service verifies the email and password, the app gets two tokens.
     * It sends the access token to load a profile and keeps the refresh token
     * to renew the session without asking for the password again.
     */
    @PostMapping(value = "/login", version = ApiVersions.V1, name = "loginV1")
    @Operation(summary = "Start a new session with email and password")
    public ResponseEntity<TokenResponse> loginV1(@Valid @RequestBody LoginRequest request,
                                                  HttpServletRequest http) {
        return ResponseEntity.ok(auth.login(request, http.getRemoteAddr()));
    }

    // POST /api/v2/auth/login uses the same service as v1. Switching between
    // URLs cannot give someone extra password guesses because both share the limits.
    @PostMapping(value = "/login", version = ApiVersions.V2, name = "loginV2")
    @Operation(summary = "Start a new session with email and password")
    public ResponseEntity<TokenResponse> loginV2(@Valid @RequestBody LoginRequest request,
                                                  HttpServletRequest http) {
        return ResponseEntity.ok(auth.login(request, http.getRemoteAddr()));
    }

    /**
     * When the access token expires, the app sends its current refresh token
     * and saves both replacements. If two screens need fresh tokens at once,
     * they should share one request. Reusing the old token can end the session.
     */
    @PostMapping(value = "/refresh", version = ApiVersions.V1)
    @Operation(summary = "Rotate a refresh token once and replace both stored tokens")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request,
                                                 HttpServletRequest http) {
        return ResponseEntity.ok(auth.refresh(request, http.getRemoteAddr()));
    }

    /**
     * Signs out one session. For example, signing out on a phone leaves a separate
     * laptop login active. The phone can no longer renew that session, although
     * its access token may still work until it expires.
     */
    @PostMapping(value = "/logout", version = ApiVersions.V1)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Revoke this refresh session. Access tokens expire separately")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LogoutRequest request) {
        
        // Spring Security supplies the verified access token through @AuthenticationPrincipal.
        // Its subject identifies the user. The refresh token in the body identifies
        // the session, so the service can check that it belongs to that user.
        auth.logout(Long.valueOf(jwt.getSubject()), request);
       
        return ResponseEntity.noContent().build();
    }
}
