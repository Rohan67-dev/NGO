package com.ngo.impact.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin())) // For H2 console (disabled by default)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                // Distinguish "not signed in" (401) from "signed in but not allowed" (403) so the SPA can react correctly
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(401);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"success\":false,\"message\":\"Authentication required\"}");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(403);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.getWriter().write("{\"success\":false,\"message\":\"Access denied: You do not have permission to perform this action\"}");
                })
            )
            .authorizeHttpRequests(auth -> auth
                // Public endpoints
                .requestMatchers("/api/auth/login", "/api/auth/register", "/api/auth/otp/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/admin/auth/login", "/api/admin/auth/logout").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/categories/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/campaigns/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/impact/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/stories/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/announcements/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/site/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/uploads/**", "/uploads/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/contact").permitAll()
                // Razorpay server-to-server webhook: authenticated by HMAC signature inside the handler
                .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                .requestMatchers("/h2-console/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/error").permitAll()
                // Admin endpoints (filter-level RBAC before controller binding + @PreAuthorize defense-in-depth)
                .requestMatchers("/api/admin/audit-logs/**").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/admin/users").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/admin/users/*/role").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/admin/settings/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/api/admin/users/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .requestMatchers("/api/admin/inventory/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers("/api/admin/reports/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers("/api/admin/purchases/export-logs/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers("/api/admin/purchases/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .requestMatchers("/api/admin/notifications/emails/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .requestMatchers("/api/admin/bulk/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF", "INVENTORY_MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/admin/products/**", "/api/admin/categories/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers(HttpMethod.PUT, "/api/admin/products/**", "/api/admin/categories/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers(HttpMethod.DELETE, "/api/admin/products/**", "/api/admin/categories/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "INVENTORY_MANAGER")
                .requestMatchers(HttpMethod.PUT, "/api/admin/orders/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "DISPATCHER")
                .requestMatchers("/api/admin/orders/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF", "DISPATCHER")
                .requestMatchers("/api/admin/payments/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF", "DISPATCHER")
                .requestMatchers("/api/admin/campaigns/**", "/api/admin/impact/**", "/api/admin/stories/**", "/api/admin/announcements/**", "/api/admin/contact-messages/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF")
                .requestMatchers(HttpMethod.GET, "/api/admin/operations/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF", "INVENTORY_MANAGER", "DISPATCHER")
                .requestMatchers("/api/admin/operations/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF")
                .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN", "STAFF", "INVENTORY_MANAGER", "DISPATCHER")
                // Customer / Authenticated endpoints
                .anyRequest().authenticated()
            );

        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With", "Accept"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
