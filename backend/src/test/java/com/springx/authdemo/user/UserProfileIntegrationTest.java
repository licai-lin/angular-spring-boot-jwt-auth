package com.springx.authdemo.user;

import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserProfileIntegrationTest extends ApiTest {

    @Test
    void updatesOnlyPresentFieldsForAuthenticatedOwner() throws Exception {
        String alice = "Bearer " + newSession().accessToken();
        register("bob" + email).andExpect(status().isCreated());
        String bob = "Bearer " + login("bob" + email).accessToken();
        mvc.perform(get(ME).header("Authorization", alice))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(patch(ME).header("Authorization", alice).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\" Alice Tan \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Alice Tan"))
                .andExpect(jsonPath("$.timezone").value("Asia/Singapore"));
        mvc.perform(patch(ME).header("Authorization", alice).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timezone\":\"Asia/Singapore\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Alice Tan"));
        mvc.perform(patch(ME).header("Authorization", alice).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value(nullValue()))
                .andExpect(jsonPath("$.timezone").value("Asia/Singapore"));
        mvc.perform(get(ME).header("Authorization", bob))
                .andExpect(jsonPath("$.timezone").value("Asia/Singapore"))
                .andExpect(jsonPath("$.displayName").value("Alice"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"timezone\":null}", "{\"timezone\":\"+08:00\"}", "{\"displayName\":\" \"}",
            "{\"id\":1}", "{\"password\":\"bad\"}", "{\"email\":\"another@example.com\"}", "{\"enabled\":false}",
            "{\"userId\":2,\"displayName\":\"changed\"}", "{\"unknown\":1}", "{\"displayName\":42}"})
    void rejectsInvalidOrProtectedFields(String body) throws Exception {
        String bearer = "Bearer " + newSession().accessToken();
        mvc.perform(patch(ME).header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousUpdateRequiresAuthentication() throws Exception {
        mvc.perform(patch(ME).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
