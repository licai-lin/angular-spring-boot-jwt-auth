package com.springx.authdemo.common.config;

import java.util.Map;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;

/**
 * Customizes OpenAPI documentation so developers can explore and test the API in Swagger UI.
 * The "bearerAuth" scheme lets developers enter a JWT in Swagger UI and send it with
 * requests to protected endpoints.
 *
 * <p>Spring loads this configuration only when dev is active and prod is inactive.
 * Spring Security handles authentication and authorization independently of Swagger UI.
 */
@Configuration
@Profile("dev & !prod")
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    // Adds error status codes and example JSON bodies to the documentation for account endpoints.
    // The API's error handlers generate the actual responses at runtime.
    @Bean
    OpenApiCustomizer accountErrors() {
        return api -> {
            var paths = api.getPaths();
            addErrors(paths.get(ApiV1.AUTH + "/register").getPost(), 400, 409, 429);
            addErrors(paths.get(ApiV1.AUTH + "/forgot-password").getPost(), 400, 429);
            addErrors(paths.get(ApiV1.AUTH + "/reset-password").getPost(), 400, 429);
            addErrors(paths.get(ApiV1.ME + "/change-password").getPost(), 400, 401, 429);
            addErrors(paths.get(ApiV1.LOGIN).getPost(), 400, 401, 429);
            addErrors(paths.get(ApiV2.LOGIN).getPost(), 400, 401, 429);
            addErrors(paths.get(ApiV1.AUTH + "/refresh").getPost(), 400, 401, 429);
            addErrors(paths.get(ApiV1.AUTH + "/logout").getPost(), 400, 401);
            addErrors(paths.get(ApiV1.ME).getGet(), 401);
            addErrors(paths.get(ApiV1.ME).getPatch(), 400, 401);
        };
    }

    private void addErrors(Operation operation, int... statuses) {
        for (int status : statuses) {
            String title = HttpStatus.valueOf(status).getReasonPhrase();
            var example = Map.of("status", status, "title", title, "detail", title);
            Content content = new Content().addMediaType("application/problem+json", new MediaType().example(example));
            operation.getResponses().addApiResponse(String.valueOf(status),
                    new ApiResponse().description(title).content(content));
        }
    }
}
