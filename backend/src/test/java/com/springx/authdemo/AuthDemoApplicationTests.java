package com.springx.authdemo;

import com.springx.authdemo.support.PostgresTest;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthDemoApplicationTests extends PostgresTest {

    @Test
    void onlyTrustedFrontendCanSendBearerHeaders(@Autowired MockMvc mvc) throws Exception {
        for (String origin : new String[]{"https://ui.authlab.test", "https://other.example"}) {
            var request = options("/api/v1/users/me")
                    .header("Origin", origin)
                    .header("Access-Control-Request-Method", "GET")
                    .header("Access-Control-Request-Headers", "authorization");
            if (origin.equals("https://ui.authlab.test")) {
                mvc.perform(request).andExpect(status().isOk())
                        .andExpect(header().string("Access-Control-Allow-Origin", origin));
            } else {
                mvc.perform(request).andExpect(status().isForbidden())
                        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
            }
        }
    }

    @Test
    void initializesFlywayAndHibernateOnIsolatedPostgres(
            @Autowired JdbcTemplate jdbc, @Autowired Flyway flyway, @Autowired EntityManagerFactory jpa) {
        assertThat(jdbc.queryForObject("show server_version", String.class)).startsWith("17.");
        String migrated = "select count(*) from flyway_schema_history where success and version = '1'";
        assertThat(jdbc.queryForObject(migrated, Long.class)).isOne();
        assertThat(flyway.info().applied()).extracting(info -> info.getVersion().toString())
                .containsExactly("1", "1.1");
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(jpa.getProperties()).containsEntry("hibernate.hbm2ddl.auto", "validate");
    }

    @Test
    void exposesOnlyHealthStatus(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"status\":\"UP\"}"));
    }

    @Test
    void deniesUnversionedAndUnsupportedProfilePaths(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/users/me")).andExpect(status().isForbidden());
    }

    @Test
    void deniesOtherPathsAndMethods(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
        String[] restricted = {"/swagger-ui/index.html", "/v3/api-docs", "/actuator/env", "/actuator/health/db"};
        for (String path : restricted) {
            mvc.perform(get(path))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403));
        }
        mvc.perform(post("/actuator/health"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}
