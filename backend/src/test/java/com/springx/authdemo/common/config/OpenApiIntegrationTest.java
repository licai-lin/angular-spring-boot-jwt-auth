package com.springx.authdemo.common.config;

import com.springx.authdemo.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("dev")
class OpenApiIntegrationTest extends PostgresTest {

    @Test
    void documentsNewPasswordLimits(@Autowired MockMvc mvc) throws Exception {
        var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        for (String field : new String[]{"RegisterRequest.properties.password",
                "ChangePasswordRequest.properties.newPassword", "ResetPasswordRequest.properties.newPassword"}) {
            String path = "$.components.schemas." + field;
            docs.andExpect(jsonPath(path + ".minLength").value(8))
                    .andExpect(jsonPath(path + ".maxLength").value(24));
        }
    }

    @Test
    void developmentDocumentsPublicAndProtectedOperations(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/{version}/users/me']").doesNotExist())
                .andExpect(jsonPath("$.paths['/users/me']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me/change-password'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/reset-password'].post.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/forgot-password'].post.responses['202']").exists())
                .andExpect(jsonPath("$.paths['/api/v2/auth/login'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v2/auth/login'].post.responses['429']").exists())
                .andExpect(jsonPath("$.paths['/api/v2/auth/login'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/auth/refresh'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me'].get.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/users/me'].patch.security[0].bearerAuth").exists());
    }
}
