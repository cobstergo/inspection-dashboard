package com.inspectstats.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.AuthCache;
import com.inspectstats.mapper.ClientMapper;
import com.inspectstats.security.ApiTokenAuthFilter;
import com.inspectstats.security.TokenProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 配置。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final TokenProvider tokenProvider;
    private final AuthCache authCache;
    private final ClientMapper clientMapper;
    private final ObjectMapper objectMapper;

    public SecurityConfig(TokenProvider tokenProvider, AuthCache authCache,
                          ClientMapper clientMapper, ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.authCache = authCache;
        this.clientMapper = clientMapper;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/actuator/**").permitAll()
                .anyRequest().authenticated()
            )
            .addFilterBefore(
                new ApiTokenAuthFilter(tokenProvider, authCache, clientMapper, objectMapper),
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
