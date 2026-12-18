package com.springx.authdemo.auth;

import java.time.Instant;

import com.springx.authdemo.auth.service.AccessTokenService;
import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefreshRollbackIntegrationTest extends ApiTest {

    @MockitoSpyBean
    AccessTokenService accessTokens;

    @Test
    void signingFailureRollsBackRevocationAndReplacement() throws Exception {
        String original = newSession().refreshToken();
        doThrow(new IllegalStateException("Simulated signing failure")).doCallRealMethod()
                .when(accessTokens).issue(anyLong(), anyLong(), anyString(), any(Instant.class));
        refresh(original).andExpect(status().isInternalServerError());
        refresh(original).andExpect(status().isOk());
    }
}
