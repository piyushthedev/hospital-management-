package com.hospital.management.config;

import com.hospital.management.security.AuthInterceptor;
import com.hospital.management.security.AuthRateLimitInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthRateLimitInterceptor authRateLimitInterceptor;
    private final AuthInterceptor authInterceptor;
    private final String[] allowedOrigins;

    public WebConfig(
            AuthRateLimitInterceptor authRateLimitInterceptor,
            AuthInterceptor authInterceptor,
            @Value("${app.cors.allowed-origins:http://localhost:3000,http://127.0.0.1:3000,http://129.225.67.7,https://129.225.67.7.sslip.io}") String[] allowedOrigins
    ) {
        this.authRateLimitInterceptor = authRateLimitInterceptor;
        this.authInterceptor = authInterceptor;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authRateLimitInterceptor).addPathPatterns("/api/auth/**").order(1);
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/**").order(2);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
