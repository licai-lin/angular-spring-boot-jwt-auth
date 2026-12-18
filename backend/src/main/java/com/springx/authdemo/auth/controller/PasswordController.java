package com.springx.authdemo.auth.controller;

import com.springx.authdemo.auth.dto.*;
import com.springx.authdemo.auth.service.PasswordRecovery;
import com.springx.authdemo.auth.service.PasswordService;
import com.springx.authdemo.common.config.ApiVersions;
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
 * Handles password changes from Settings and password recovery from the sign-in screen.
 * Spring checks the JSON fields marked for validation before calling each method.
 * For example, {@code @Valid} rejects a blank email before we request a reset link.
 * The services check the user's proof of identity and update the account.
 */
@RestController
@Tag(name = "Passwords")
public class PasswordController {

    private final PasswordService passwords;
    private final PasswordRecovery recovery;

    public PasswordController(PasswordService passwords, PasswordRecovery recovery) {
        this.passwords = passwords;
        this.recovery = recovery;
    }

    /**
     * A signed-in user must still enter the current password. This keeps someone
     * who finds an unlocked phone from changing the password just because the app is open.
     * After a successful change, every device must sign in again.
     */
    @PostMapping(value = "/users/me/change-password", version = ApiVersions.V1)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Verify the current password, replace it and end all sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> change(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request) {

        String jwtToken = jwt.getTokenValue();
       
        // Spring Security supplies the verified JWT through @AuthenticationPrincipal.
        // Its subject identifies the account, so the caller cannot choose another user's ID.
        String jwtString = jwt.getSubject();
        passwords.change(Long.valueOf(jwtString), request);
        return ResponseEntity.noContent().build();
    }

    /**
     * Starts recovery without signing in. A background worker checks the email address
     * and sends a link if the account is enabled. The current password still works.
     */
    @PostMapping(value = "/auth/forgot-password", version = ApiVersions.V1)
    @Operation(summary = "Request a reset link if the email belongs to an enabled account")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResponseEntity<Void> forgot(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
       
        // Recovery limits requests by IP address and email to help prevent inbox flooding.
        recovery.request(request.email(), http.getRemoteAddr());
       
        // The same 202 response for known and unknown addresses keeps account membership
        // private. It does not guarantee that an email arrived.
        return ResponseEntity.accepted().build();
    }

    /**
     * Finishes recovery when the user submits the token from the email with a new password.
     * Opening the link only shows the form. Once a reset succeeds, the service ends all
     * sessions and rejects the same link if someone tries it again in a second tab.
     */
    @PostMapping(value = "/auth/reset-password", version = ApiVersions.V1)
    @Operation(summary = "Use a reset link once and end all sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> reset(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        
        // This endpoint is open to signed-out users, so the service limits attempts by IP address.
        passwords.reset(request, http.getRemoteAddr());

        return ResponseEntity.noContent().build();
    }
}
