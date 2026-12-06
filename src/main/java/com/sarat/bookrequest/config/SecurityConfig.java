package com.sarat.bookrequest.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sarat.bookrequest.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter, ObjectMapper objectMapper) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/forgot-password",
                                "/api/auth/reset-password", "/api/health",
                                "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs/**").permitAll()
                        // ADMIN-only areas first (rule order matters):
                        // user management, deletes, CSV import,
                        // announcements and the test-email button.
                        .requestMatchers("/api/admin/users", "/api/admin/users/**")
                                .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/admin/requests/**")
                                .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/requests/import")
                                .hasRole("ADMIN")
                        .requestMatchers("/api/admin/announcements",
                                "/api/admin/announcements/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/admin/dashboard/test-email")
                                .hasRole("ADMIN")
                        .requestMatchers("/api/admin/backup", "/api/admin/backup/**")
                                .hasRole("ADMIN")
                        .requestMatchers("/api/admin/presence",
                                "/api/admin/presence/**").hasRole("ADMIN")
                        // Ownership transfer is sensitive: reassigning a
                        // book to another user is ADMIN-only (helpers
                        // keep the staff-assignment feature instead).
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/admin/requests/*/reassign").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/admin/requests/bulk-reassign",
                                "/api/admin/requests/reassign-all").hasRole("ADMIN")
                        // Everything else under /api/admin/** (requests
                        // read/update/status/pages/notes/priority/bulk,
                        // dashboard, notifications, activity) is open to
                        // ADMIN and the limited HELPER role.
                        .requestMatchers("/api/admin/**").hasAnyRole("ADMIN", "HELPER")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(response, HttpStatus.UNAUTHORIZED,
                                        "Authentication required. Please log in."))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeError(response, HttpStatus.FORBIDDEN,
                                        "Access denied.")))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Frontend is served from Vercel; the API uses Bearer tokens, not cookies.
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        // Content-Disposition is exposed so the backup download can read
        // the server-provided filename from the fetch response.
        config.setExposedHeaders(List.of("Authorization", "Content-Disposition"));
        config.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message) {
        try {
            response.setStatus(status.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), new ErrorResponse(message));
        } catch (Exception ignored) {
            // Response already committed; nothing more we can do.
        }
    }
}
