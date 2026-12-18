package com.springx.authdemo.auth;

import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;

import com.springx.authdemo.auth.security.JwtProperties;
import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class JwtAuthenticationIntegrationTest extends ApiTest {

    @Autowired
    JwtEncoder encoder;
    @Autowired
    JwtProperties settings;

    @Test
    void rejectsInvalidSignedClaimsAndWrongKey() throws Exception {
        register(email).andExpect(status().isCreated());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(settings.issuer())
                .subject(userId().toString())
                .issuedAt(Instant.now().minusSeconds(100));
        reject("malformed");
        reject(sign(encoder, claims));
        claims.audience(List.of(settings.audience()));
        reject(sign(encoder, claims));
        claims.expiresAt(Instant.now().minusSeconds(5));
        reject(sign(encoder, claims));
        claims.expiresAt(Instant.now().plusSeconds(600));
        mvc.perform(get(ME).header("Authorization", "Bearer " + sign(encoder, claims)))
                .andExpect(status().isOk());

        JwtEncoder otherAlgorithm = NimbusJwtEncoder.withKeyPair(
                (RSAPublicKey) signingKeys.getPublic(), (RSAPrivateKey) signingKeys.getPrivate())
                .algorithm(SignatureAlgorithm.RS512).build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS512).build();
        reject(otherAlgorithm.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue());

        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        var other = generator.generateKeyPair();
        JwtEncoder wrongKey = NimbusJwtEncoder.withKeyPair(
                (RSAPublicKey) other.getPublic(), (RSAPrivateKey) other.getPrivate()).build();
        reject(sign(wrongKey, claims));
        reject(sign(encoder, claims.issuer("https://elsewhere.example.org")));
        reject(sign(encoder, claims.issuer(settings.issuer()).audience(List.of("another-api"))));
        reject(sign(encoder, claims.audience(List.of(settings.audience())).subject("Alice")));
        reject(sign(encoder, claims.subject(userId().toString()).issuedAt(Instant.now().plusSeconds(80))));
    }

    private String sign(JwtEncoder encoder, JwtClaimsSet.Builder claims) {
        return encoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }

    private void reject(String token) throws Exception {
        mvc.perform(get(ME).header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void revokedAccountCannotUseUnexpiredCredentials() throws Exception {
        var session = newSession();
        mvc.perform(get("/api/v1/forbidden").header("Authorization", "Bearer " + session.accessToken()))
                .andExpect(status().isForbidden());
        jdbc.update("update users set enabled = false where email = ?", email);
        reject(session.accessToken());
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
        jdbc.update("delete from users where email = ?", email);
        reject(session.accessToken());
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
    }
}
