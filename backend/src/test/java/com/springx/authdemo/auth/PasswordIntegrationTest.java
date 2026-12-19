package com.springx.authdemo.auth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import com.springx.authdemo.auth.dto.TokenResponse;
import com.springx.authdemo.auth.service.RefreshTokenService;
import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PasswordIntegrationTest extends ApiTest {

    private static final String NEXT = " Abcde! ";
    private static final String CHANGE = ME + "/change-password";

    @MockitoBean
    JavaMailSender mail;

    @Autowired
    RefreshTokenService sessions;

    @ParameterizedTest
    @ValueSource(ints = {128, 129})
    void verifiesExistingPasswordWithoutLengthLimits(int length, @Autowired PasswordEncoder encoder) throws Exception {
        register(email).andExpect(status().isCreated());
        String legacy = "a".repeat(length);
        jdbc.update("update users set password_hash = ? where email = ?", encoder.encode(legacy), email);
        var session = pair(submit("login", Map.of("email", email, "password", legacy)));
        change(session, legacy, NEXT).andExpect(status().isNoContent());
    }

    @Test
    void changeRequiresAuthenticationAndCorrectPasswordAndRevokesOnlyOwner() throws Exception {
        var first = newSession();
        var second = login(email);
        String other = UUID.randomUUID() + "@example.org";
        register(other).andExpect(status().isCreated());
        var intact = login(other);
        String token = requestLink();
        mvc.perform(post(CHANGE)).andExpect(status().isUnauthorized());
        change(first, "wrong", NEXT).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));
        change(first, PASSWORD, "Short!").andExpect(status().isBadRequest());
        change(first, PASSWORD, "A!" + "a".repeat(23)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        change(first, PASSWORD, "MissingSymbol").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        change(first, PASSWORD, NEXT).andExpect(status().isNoContent());
        rejected(first);
        rejected(second);
        reset(token).andExpect(status().isBadRequest());
        refresh(intact.refreshToken()).andExpect(status().isOk());
        assertThatThrownBy(() -> sessions.startSession(userId(), 0))
                .isInstanceOf(BadCredentialsException.class);
        verifyLogin();
    }

    @Test
    void resetIsSingleUseAndRevokesSessionsImmediately() throws Exception {
        var session = newSession();
        String token = requestLink();
        String digest = jdbc.queryForObject("select reset_token_hash from users where id = ?", String.class, userId());
        assertThat(digest).matches("[a-f0-9]{64}").isNotEqualTo(token);
        submit("reset-password", Map.of("token", token, "newPassword", "A!" + "a".repeat(23)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        submit("reset-password", Map.of("token", token, "newPassword", "Short!")).andExpect(status().isBadRequest());
        submit("reset-password", Map.of("token", token, "newPassword", "lowercase!"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        reset(token).andExpect(status().isNoContent());
        reset(token).andExpect(status().isBadRequest());
        rejected(session);
        verifyLogin();
    }

    @Test
    void onlyOneConcurrentResetCanCommit() throws Exception {
        newSession();
        String token = requestLink();
        CyclicBarrier start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return reset(token).andReturn().getResponse().getStatus();
            });
            start.await();
            int second = reset(token).andReturn().getResponse().getStatus();
            assertThat(new int[]{first.get(), second}).containsExactlyInAnyOrder(204, 400);
        }
    }

    @Test
    void rejectsReplacedExpiredMalformedAndDisabledLinks() throws Exception {
        newSession();
        String first = requestLink();
        String second = requestLink();
        reset(first).andExpect(status().isBadRequest());
        jdbc.update("update users set reset_expires_at = now() where id = ?", userId());
        reset(second).andExpect(status().isBadRequest());
        reset("malformed").andExpect(status().isBadRequest());
        login(email);
        String third = requestLink();
        jdbc.update("update users set enabled = false where id = ?", userId());
        reset(third).andExpect(status().isBadRequest());
    }

    @Test
    void unknownEmailGetsSameEmptyResponseAndLimitsAsExistingAccount() throws Exception {
        for (int i = 0; i < 3; i++) {
            forgot();
        }
        submit("forgot-password", Map.of("email", email)).andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        verify(mail, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void attemptsMailOnRequestThreadAndStillAcceptsAuthenticationFailure() throws Exception {
        register(email).andExpect(status().isCreated());
        Thread requestThread = Thread.currentThread();
        doAnswer(invocation -> {
            assertThat(Thread.currentThread()).isSameAs(requestThread);
            throw new MailAuthenticationException("SMTP authentication failed");
        }).when(mail).send(any(SimpleMailMessage.class));

        forgot();

        verify(mail).send(any(SimpleMailMessage.class));
    }

    private void forgot() throws Exception {
        submit("forgot-password", Map.of("email", " " + email.toUpperCase(java.util.Locale.ROOT) + " "))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
    }

    private String requestLink() throws Exception {
        clearInvocations(mail);
        forgot();
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertThat(sent.getValue().getTo()).containsExactly(email);
        var match = Pattern.compile("https://ui\\.authlab\\.test/reset-password#token=([A-Za-z0-9_-]{43})")
                .matcher(sent.getValue().getText());
        assertThat(match.find()).isTrue();
        return match.group(1);
    }

    private ResultActions reset(String token) throws Exception {
        return submit("reset-password", Map.of("token", token, "newPassword", NEXT));
    }

    private ResultActions change(TokenResponse session, String current, String next) throws Exception {
        return mvc.perform(post(CHANGE).header("Authorization", "Bearer " + session.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("currentPassword", current, "newPassword", next))));
    }

    private void rejected(TokenResponse session) throws Exception {
        mvc.perform(get(ME).header("Authorization", "Bearer " + session.accessToken()))
                .andExpect(status().isUnauthorized());
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
    }

    private void verifyLogin() throws Exception {
        submit("login", Map.of("email", email, "password", PASSWORD)).andExpect(status().isUnauthorized());
        var current = pair(submit("login", Map.of("email", email, "password", NEXT)));
        var rotated = pair(refresh(current.refreshToken()));
        mvc.perform(get(ME).header("Authorization", "Bearer " + rotated.accessToken())).andExpect(status().isOk());
    }
}
