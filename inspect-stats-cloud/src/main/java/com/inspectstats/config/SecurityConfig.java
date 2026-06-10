package com.inspectstats.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inspectstats.cache.AuthCache;
import com.inspectstats.repository.ClientRepository;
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
 * <p>禁用默认的 Session/CSRF，使用自定义 {@link ApiTokenAuthFilter}。</p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final TokenProvider tokenProvider;
    private final AuthCache authCache;
    private final ClientRepository clientRepository;
    private final ObjectMapper objectMapper;

    public SecurityConfig(TokenProvider tokenProvider, AuthCache authCache,
                          ClientRepository clientRepository, ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.authCache = authCache;
        this.clientRepository = clientRepository;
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
                new ApiTokenAuthFilter(tokenProvider, authCache, clientRepository, objectMapper),
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }
}
