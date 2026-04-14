package com.example.tenantdemo.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the JwtFilter for all API routes.
 *
 * The filter populates request.setAttribute("userDO", ...) so that
 * controllers can read it via @RequestAttribute("userDO") UserDO userDO.
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig {

    private final JwtFilter jwtFilter;

    @Bean
    public FilterRegistrationBean<JwtFilter> jwtFilterRegistration() {
        FilterRegistrationBean<JwtFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(jwtFilter);
        registration.addUrlPatterns("/api/*");   // apply to all /api/** routes
        registration.setOrder(1);
        return registration;
    }
}
