package com.springx.authdemo.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoginIntegrationTest extends ApiTest {

    @Test
    void issuesBearerCredentialsAndOnlyPersistsDigest() throws Exception {
        register(email).andExpect(status().isCreated());
        var login = submit("login", Map.of("email", email, "password", PASSWORD));
        login.andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        var session = pair(login);
        assertThat(session.tokenType()).isEqualTo("Bearer");
        assertThat(session.expiresIn()).isEqualTo(900);
        assertThat(session.refreshToken()).matches("[A-Za-z0-9_-]{43}");
        String digest = jdbc.queryForObject("select token_hash from refresh_tokens where user_id = ?",
                String.class, userId());
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] expected = sha256.digest(session.refreshToken().getBytes(StandardCharsets.UTF_8));
        assertThat(digest).isEqualTo(HexFormat.of().formatHex(expected));
    }

    @Test
    void loginVersionSelectsTheHandlerAndBothIssueUsableTokens() throws Exception {
        register(email).andExpect(status().isCreated());
        var body = Map.of("email", email, "password", PASSWORD);
        var v1 = pair(submit("login", body).andExpect(handler().methodName("loginV1")));
        var v2 = pair(mvc.perform(post("/api/v2/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(body)))
                .andExpect(handler().methodName("loginV2")));
        for (var session : java.util.List.of(v1, v2)) {
            mvc.perform(get(ME).header("Authorization", "Bearer " + session.accessToken()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
            refresh(session.refreshToken()).andExpect(status().isOk());
        }
    }

    @Test
    void deniesOtherLoginVersionsAndV2Registration() throws Exception {
        mvc.perform(post("/api/v3/auth/login")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v2/auth/register")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/auth/login")).andExpect(status().isUnauthorized());
    }

    @Test
    void loginErrorsDoNotDiscloseAccountState() throws Exception {
        register(email).andExpect(status().isCreated());
        String wrong = failure(email, "wrong");
        assertThat(failure("unknown" + email, PASSWORD)).isEqualTo(wrong);
        jdbc.update("update users set enabled = false where email = ?", email);
        assertThat(failure(email, PASSWORD)).isEqualTo(wrong);
        submit("login", Map.of("email", "bad")).andExpect(status().isBadRequest());
    }

    @Test
    void throttlesRepeatedAuthenticationFailures() throws Exception {
        for (int i = 0; i < 5; i++) {
            failure(email, "wrong");
        }
        mvc.perform(post("/api/v2/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("email", email, "password", "wrong"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        submit("login", Map.of("email", email.toUpperCase(), "password", "wrong"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    private String failure(String address, String password) throws Exception {
        return submit("login", Map.of("email", address, "password", password))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid email or password."))
                .andReturn().getResponse().getContentAsString();
    }
}
