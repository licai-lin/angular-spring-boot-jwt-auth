package com.springx.authdemo.auth;

import java.util.Map;

import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LogoutIntegrationTest extends ApiTest {

    @Test
    void endsOnlyTheRequestedSessionAndKeepsJwtUntilExpiry() throws Exception {
        var session = newSession();
        var otherDevice = login(email);
        submit("logout", Map.of("refreshToken", session.refreshToken())).andExpect(status().isUnauthorized());
        logout(session.accessToken(), session.refreshToken()).andExpect(status().isNoContent());
        logout(session.accessToken(), session.refreshToken()).andExpect(status().isNoContent());
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
        refresh(otherDevice.refreshToken()).andExpect(status().isOk());
        mvc.perform(get(ME).header("Authorization", "Bearer " + session.accessToken())).andExpect(status().isOk());
    }

    @Test
    void cannotLogOutAnotherAccount() throws Exception {
        var alice = newSession();
        register("bob" + email).andExpect(status().isCreated());
        var bob = login("bob" + email);
        logout(alice.accessToken(), bob.refreshToken()).andExpect(status().isNoContent());
        refresh(bob.refreshToken()).andExpect(status().isOk());
    }
}
