package com.springx.authdemo.common.config;

import com.springx.authdemo.AuthDemoApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix("/api/{version}",
                HandlerTypePredicate.forBasePackageClass(AuthDemoApplication.class));
    }

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        // The API prefix requires a version. Swagger and health routes have no version.
        configurer.usePathSegment(1, path -> path.pathWithinApplication().value().startsWith("/api/"))
                .setVersionRequired(false);
    }
}
