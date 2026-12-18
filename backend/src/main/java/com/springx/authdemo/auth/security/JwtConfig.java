package com.springx.authdemo.auth.security;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

// AuthLab uses a JSON Web Token (JWT) so users can make requests without
// sending their password each time. At startup, Spring calls these @Bean methods
// to prepare the tools that issue access tokens and check them on later requests.
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    // Load the keys once so the app can sign and verify tokens without reading
    // the files on every request. @Value supplies the configured file locations.
    @Bean
    KeyPair signingKeys(@Value("${authlab.keys.private-path}") Path privatePath,
            @Value("${authlab.keys.public-path}") Path publicPath) throws IOException {

        try (var secret = Files.newInputStream(privatePath);
                var verification = Files.newInputStream(publicPath)) {

            // Convert the file contents into key objects that Java can use.
            RSAPrivateKey privateKey = RsaKeyConverters.pkcs8().convert(secret);
            RSAPublicKey publicKey = RsaKeyConverters.x509().convert(verification);

            // An RSA key pair shares a number called the modulus. Stop startup if
            // the keys have different moduli or fall below our 3072-bit minimum.
            if (publicKey.getModulus().bitLength() < 3072
                    || !publicKey.getModulus().equals(privateKey.getModulus())) {
                throw new IllegalArgumentException("Expected a matching RSA key pair of at least 3072 bits");
            }
            return new KeyPair(publicKey, privateKey);
        }
    }

    // After login or refresh, AccessTokenService uses this encoder to turn
    // details like the user ID and expiration time into a signed access token.
    @Bean
    JwtEncoder jwtEncoder(KeyPair keys) {

        // Signing with the private key lets the API detect changes to the token.
        // For example, editing the user ID would make the signature invalid.
        return NimbusJwtEncoder.withKeyPair((RSAPublicKey) keys.getPublic(), (RSAPrivateKey) keys.getPrivate())
                .build();
    }

    // Spring Security uses this decoder when a client sends a bearer token.
    // For example, it checks the token before GET /api/v1/users/me returns a profile.
    @Bean
    JwtDecoder jwtDecoder(KeyPair keys, JwtProperties settings, Clock clock, UserRepository users) {

        // Verify the signature with the public key before trusting any token data.
        // Accept only RS256, the signing algorithm this API expects.
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keys.getPublic())
                .signatureAlgorithm(SignatureAlgorithm.RS256).build();

        // Require an expiration time (exp) so a token cannot stay valid forever.
        // Use the application's clock and give no extra time after expiration.
        JwtTimestampValidator timestamp = new JwtTimestampValidator(Duration.ZERO);

        timestamp.setClock(clock);

        timestamp.setAllowEmptyExpiryClaim(false);

        // Each field in a JWT is called a claim. Even a correctly signed token
        // must come from the expected issuer (iss) and be intended for this API.
        OAuth2TokenValidator<Jwt> claims = new DelegatingOAuth2TokenValidator<>(

                timestamp, new JwtIssuerValidator(settings.issuer()),

                // A token can name several recipients (aud). Our API must be on the list.
                new JwtClaimValidator<List<String>>("aud",
                        audiences -> audiences != null && audiences.contains(settings.audience())),

                // Reject a missing issue time (iat) or one in the future.
                new JwtClaimValidator<Instant>("iat",
                        issued -> issued != null && !issued.isAfter(clock.instant())));

        // The account may have changed since login. After the claims pass, check
        // that the account is still enabled and its password version still matches.
        // This prevents an old token from working after a password reset.
        decoder.setJwtValidator(new ActiveAccountValidator(claims, users));
        
        return decoder;
    }
}
