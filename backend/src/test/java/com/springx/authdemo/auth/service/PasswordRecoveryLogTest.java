package com.springx.authdemo.auth.service;

import jakarta.mail.AuthenticationFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordRecoveryLogTest {

    @Test
    void keepsOnlyStatusCodesFromNestedAuthenticationReplies() {
        var reply = new AuthenticationFailedException("535-5.7.8 user@example.com rejected");
        assertThat(PasswordRecovery.smtpStatus(new MailAuthenticationException(reply))).isEqualTo("535 5.7.8");
        assertThat(PasswordRecovery.smtpStatus(new AuthenticationFailedException("454 temporary failure")))
                .isEqualTo("454");
    }

    @Test
    void ignoresUnexpectedMessagesAndUnrelatedErrors() {
        assertThat(PasswordRecovery.smtpStatus(new AuthenticationFailedException("user@example.com")))
                .isEqualTo("unavailable");
        assertThat(PasswordRecovery.smtpStatus(new IllegalStateException("535 unrelated")))
                .isEqualTo("unavailable");
    }
}
