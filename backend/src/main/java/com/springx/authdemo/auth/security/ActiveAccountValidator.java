package com.springx.authdemo.auth.security;

import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.Jwt;

final class ActiveAccountValidator implements OAuth2TokenValidator<Jwt> {

    private final OAuth2TokenValidator<Jwt> claims;
    private final UserRepository users;

    ActiveAccountValidator(OAuth2TokenValidator<Jwt> claims, UserRepository users) {
        this.claims = claims;
        this.users = users;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        // Only query the database after the standard claims have passed.
        OAuth2TokenValidatorResult result = claims.validate(jwt);
        if (result.hasErrors()) {
            return result;
        }
        try {
            // The JWT subject is the numeric user ID.
            long id = Long.parseLong(jwt.getSubject());
            
            // JWTs issued before V1.1 remain valid only until the first password change.
            long version = jwt.hasClaim("pwd_ver") ? Long.parseLong(jwt.getClaimAsString("pwd_ver")) : 0;
            if (id > 0 && users.existsByIdAndEnabledTrueAndPasswordVersion(id, version)) {
                return result;
            }
        } catch (NumberFormatException ignored) {
            // Missing and malformed subjects receive the same challenge.
        }
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
