package com.springx.authdemo.support;

import java.util.Map;
import java.util.UUID;

import com.springx.authdemo.auth.dto.TokenResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public abstract class ApiTest extends PostgresTest {

    protected static final String PASSWORD = "An example pass9!";
    protected static final String ME = "/api/v1/users/me";
    protected final String email = UUID.randomUUID() + "@example.com";
    private final String address = UUID.randomUUID().toString();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected ObjectMapper json;

    protected ResultActions submit(String action, Object body) throws Exception {
        return mvc.perform(post("/api/v1/auth/" + action)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    protected ResultActions register(String email) throws Exception {
        return submit("register", Map.of("email", email, "password", PASSWORD,
                "timezone", "Asia/Singapore", "displayName", " Alice "));
    }

    protected TokenResponse login(String email) throws Exception {
        return pair(submit("login", Map.of("email", email, "password", PASSWORD)));
    }

    protected TokenResponse newSession() throws Exception {
        register(email).andExpect(status().isCreated());
        return login(email);
    }

    protected TokenResponse pair(ResultActions response) throws Exception {
        byte[] bytes = response.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return json.readValue(bytes, TokenResponse.class);
    }

    protected ResultActions refresh(String token) throws Exception {
        return submit("refresh", Map.of("refreshToken", token));
    }

    protected ResultActions logout(String accessToken, String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("refreshToken", token))));
    }

    protected Long userId() {
        return jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }
}
