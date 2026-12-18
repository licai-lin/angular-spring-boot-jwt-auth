package com.springx.authdemo.auth;

import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegistrationIntegrationTest extends ApiTest {

    @Test
    void normalizesAndHashesCredentials(@Autowired PasswordEncoder encoder) throws Exception {
        register(" " + email.toUpperCase() + " ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.displayName").value("Alice"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
        String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class, email);
        assertThat(hash).startsWith("$argon2id$");
        assertThat(encoder.matches(PASSWORD, hash)).isTrue();
        register(email).andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidInputsWithoutSaving() throws Exception {
        submit("register", Map.of("email", "bad", "password", PASSWORD, "timezone", "UTC"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("email"));
        submit("register", Map.of("email", email, "password", PASSWORD, "timezone", "unknown"))
                .andExpect(status().isBadRequest());
        submit("register", Map.of("email", email, "password", PASSWORD, "timezone", "UTC", "enabled", true))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Long.class, email)).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 8, 24, 25})
    void measuresPasswordByUnicodeCodePoints(int length) throws Exception {
        int expected = length == 7 || length == 25 ? 400 : 201;
        submit("register", Map.of("email", email, "password", "Aa" + "🌏".repeat(length - 2), "timezone", "UTC"))
                .andExpect(status().is(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abcdefgh", "ABCDEFGH", "12345678", "!!!!!!!!", " abcdef ",
            "abcdefg!", "ABCDEFG!", "Abcdefg1", "Abcdefg "})
    void rejectsPasswordsMissingRequiredCharacters(String password) throws Exception {
        submit("register", Map.of("email", email, "password", password, "timezone", "UTC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(jsonPath("$.errors[0].message").value(PasswordPolicy.REQUIREMENTS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Abcdefg!", " École$ "})
    void acceptsPasswordsWithoutDigits(String password) throws Exception {
        submit("register", Map.of("email", email, "password", password, "timezone", "UTC"))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsBlankPassword() throws Exception {
        String password = " ".repeat(8);
        submit("register", Map.of("email", email, "password", password, "timezone", "UTC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void concurrentRegistrationsCreateOnlyOneAccount() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return register(email).andReturn().getResponse().getStatus();
            });
            start.await();
            int second = register(email).andReturn().getResponse().getStatus();
            assertThat(new int[]{first.get(), second}).containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Long.class, email)).isOne();
    }
}
