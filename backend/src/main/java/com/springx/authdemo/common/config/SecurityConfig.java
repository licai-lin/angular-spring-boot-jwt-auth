package com.springx.authdemo.common.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import com.springx.authdemo.auth.security.SecurityProblemHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

// @Configuration tells Spring to look here for objects it should create and manage.
// Each @Bean method returns one such object. Spring supplies the method arguments by type.
@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        // Registration hashes the password. Login checks the submitted password against that hash.
        // Argon2 settings in order: 16 salt bytes, 32 hash bytes, 1 lane, 19 MiB in KiB, 2 iterations.
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
        // The manager delegates login to this provider. It loads the account through "users"
        // and uses the encoder above to check the password.
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        // Still check the password if an account check fails, so failure times are more alike.
        provider.setAlwaysPerformAdditionalChecksOnUser(true);
        return new ProviderManager(provider);
    }

    // A filter chain runs security checks before a request reaches a controller.
    // Spring uses the first matching chain. @Order(1) puts this one before infrastructure().
    @Bean
    @Order(1)
    SecurityFilterChain api(HttpSecurity http, JwtDecoder decoder, SecurityProblemHandler errors,
            @Value("${authlab.recovery.origin}") String frontendOrigin) throws Exception {
        http.securityMatcher(ApiV1.BASE_PATH + "/**", ApiV2.LOGIN);
        // Only the same frontend that receives recovery links can read cross-origin API responses.
        CorsConfiguration policy = new CorsConfiguration();
        policy.setAllowedOrigins(List.of(frontendOrigin));
        policy.setAllowedMethods(List.of("GET", "POST", "PATCH"));
        policy.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        policy.setExposedHeaders(List.of("Retry-After"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", policy);
        http.cors(cors -> cors.configurationSource(source));

        // The arrow (->) defines a Java lambda. Spring passes in the logout settings,
        // and we disable its built-in logout so our own logout controller handles it.
        http.logout(logout -> logout.disable());
        // STATELESS means Spring Security won't remember a login in an HTTP session.
        // Clients send an access token with each protected request.
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        // Skip cross-site request forgery (CSRF) checks only for this API. Clients send credentials
        // in JSON or a bearer header. Revisit this if browsers ever send login cookies automatically.
        http.csrf(csrf -> csrf.ignoringRequestMatchers(ApiV1.BASE_PATH + "/**", ApiV2.LOGIN));

        // The first matching method and path decide access. permitAll() lets the controller
        // check credentials such as a password or refresh token without requiring an access token.
        // authenticated() requires a verified identity. denyAll() blocks every remaining request.
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers(HttpMethod.POST, ApiV1.AUTH + "/register", ApiV1.LOGIN, ApiV2.LOGIN,
                        ApiV1.AUTH + "/refresh", ApiV1.AUTH + "/forgot-password",
                        ApiV1.AUTH + "/reset-password").permitAll()
                .requestMatchers(HttpMethod.POST, ApiV1.ME + "/change-password").authenticated()
                .requestMatchers(HttpMethod.POST, ApiV1.AUTH + "/logout").authenticated()
                .requestMatchers(HttpMethod.GET, ApiV1.ME).authenticated()
                .requestMatchers(HttpMethod.PATCH, ApiV1.ME).authenticated()
                .anyRequest().denyAll());

        // When a request includes "Authorization: Bearer <token>", Spring uses the decoder
        // to verify the JSON Web Token (JWT) before applying the access rules above.
        http.oauth2ResourceServer(server -> server
                .jwt(jwt -> jwt.decoder(decoder))
                .authenticationEntryPoint(errors)
                .accessDeniedHandler(errors));

        // Reuse the same JSON error format when the access rules reject a request.
        // A missing required token gives 401. An authenticated user denied access gets 403.
        http.exceptionHandling(handler -> handler.authenticationEntryPoint(errors).accessDeniedHandler(errors));
        return http.build();
    }

    // With no securityMatcher, this chain handles every request the API chain didn't match.
    @Bean
    SecurityFilterChain infrastructure(HttpSecurity http, Environment environment,
                                       SecurityProblemHandler errors) throws Exception {
        http.logout(logout -> logout.disable());
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        http.authorizeHttpRequests(requests -> {
            requests.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll();
            // Profiles select settings for an environment. "&" means AND and "!" means NOT.
            // Swagger documentation is public only when dev is active and prod is inactive.
            if (environment.acceptsProfiles(Profiles.of("dev & !prod"))) {
                requests.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**",
                        "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll();
            }
            requests.anyRequest().denyAll();
        });
        
        // For these paths, even callers without a login receive 403 when access is denied.
        http.exceptionHandling(handler -> handler
                .authenticationEntryPoint((request, response, exception) -> errors.forbidden(request, response))
                .accessDeniedHandler(errors));

        // Keep CSRF protection enabled for requests outside the API.
        return http.build();
    }
}
