package com.hoopr.security;

import com.hoopr.auth.AuthSettings;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.*;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.filter.CorsFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(AuthSettings.class)
public class SecurityConfig {
    @Bean Clock clock() { return Clock.systemUTC(); }
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean CorsFilter corsFilter(AuthSettings settings) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(settings.origins()); cors.setAllowCredentials(true);
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN", "Idempotency-Key"));
        var source = new UrlBasedCorsConfigurationSource(); source.registerCorsConfiguration("/**", cors);
        var filter = new CorsFilter(source);
        filter.setCorsProcessor(new DefaultCorsProcessor() {
            @Override protected void rejectRequest(org.springframework.http.server.ServerHttpResponse response) throws IOException {
                response.setStatusCode(org.springframework.http.HttpStatus.FORBIDDEN);
                response.getHeaders().setContentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON);
                response.getHeaders().setCacheControl("no-store");
                response.getBody().write("{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Origin is not allowed.\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                response.flush();
            }
        });
        return filter;
    }
    @Bean FilterRegistrationBean<CorsFilter> corsRegistration(CorsFilter corsFilter) {
        var registration = new FilterRegistrationBean<>(corsFilter);
        registration.setEnabled(false); return registration; // Runs only inside the security chain.
    }
    @Bean JwtEncoder jwtEncoder(AuthSettings settings) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(Base64.getDecoder().decode(settings.jwtSecret())));
    }
    @Bean JwtDecoder jwtDecoder(AuthSettings settings, Clock clock, com.hoopr.auth.SessionRepository sessions) {
        var decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(
                Base64.getDecoder().decode(settings.jwtSecret()), "HmacSHA256")).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamp = new JwtTimestampValidator(Duration.ZERO); timestamp.setClock(clock);
        OAuth2TokenValidator<Jwt> claims = token -> {
            try {
                UUID.fromString(token.getSubject());
                UUID sessionId=UUID.fromString(token.getClaimAsString("sid"));
                if (token.getExpiresAt() != null && token.getIssuedAt() != null
                        && !token.getIssuedAt().isAfter(clock.instant())
                        && token.getExpiresAt().isAfter(token.getIssuedAt())
                        && Duration.between(token.getIssuedAt(), token.getExpiresAt()).compareTo(Duration.ofMinutes(15)) <= 0
                        && token.getAudience().contains("hoopr-api")
                        && List.of("USER", "ADMIN").contains(token.getClaimAsString("role"))
                        && sessions.active(sessionId,UUID.fromString(token.getSubject()),clock.instant(),token.getClaimAsString("role")))
                    return OAuth2TokenValidatorResult.success();
            } catch (RuntimeException ignored) { }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp,
                new JwtIssuerValidator(settings.issuer()), claims));
        return decoder;
    }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, AuthSettings settings,
            org.springframework.beans.factory.ObjectProvider<com.hoopr.auth.AdminStepUp> stepUp) throws Exception {
        var csrfRepo = new CookieCsrfTokenRepository();
        csrfRepo.setCookieCustomizer(c -> c.httpOnly(true).secure(settings.cookieSecure())
                .sameSite(settings.cookieSameSite()).path("/api/v1/auth"));
        // Return CSRF in JSON, keep the matching cookie HttpOnly; no server HTTP session.
        var csrfHandler = new CsrfTokenRequestAttributeHandler();
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role"); authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter(); converter.setJwtGrantedAuthoritiesConverter(authorities);
        return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable())
                .cors(c -> { })
                .csrf(c -> c.csrfTokenRepository(csrfRepo).csrfTokenRequestHandler(csrfHandler)
                        .ignoringRequestMatchers(r -> "POST".equals(r.getMethod()) &&
                                Set.of("/api/v1/mobile/auth/register", "/api/v1/mobile/auth/login",
                                        "/api/v1/mobile/auth/refresh", "/api/v1/mobile/auth/logout",
                                        "/api/v1/mobile/auth/otp/request", "/api/v1/mobile/auth/otp/verify", "/api/v1/mobile/auth/registration/request", "/api/v1/mobile/auth/guest/request", "/api/v1/mobile/auth/google")
                                        .contains(r.getRequestURI().substring(r.getContextPath().length())))
                        // Only bearer-authenticated business requests bypass CSRF, never cookie auth routes.
                        .ignoringRequestMatchers(r -> !r.getRequestURI().startsWith(r.getContextPath() + "/api/v1/auth/")
                                && r.getHeader("Authorization") != null && r.getHeader("Authorization").startsWith("Bearer ")))
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                            FilterChain chain) throws ServletException, IOException {
                        if ("POST".equals(request.getMethod()) && request.getRequestURI().startsWith(request.getContextPath() + "/api/v1/auth/")
                                && !settings.origins().contains(request.getHeader("Origin"))) {
                            problem(response, 403); return;
                        }
                        chain.doFilter(request, response);
                    }
                }, CsrfFilter.class)
                .addFilterAfter(new OncePerRequestFilter() {
                    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
                        if(request.getRequestURI().startsWith(request.getContextPath()+"/api/v1/admin/")) {
                            var authentication=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                            if(authentication instanceof JwtAuthenticationToken token && token.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADMIN"))) {
                                var verifier=stepUp.getIfAvailable();
                                try { if(verifier==null||!verifier.verified(token.getToken())) {problem(response,403);return;} }
                                catch(com.hoopr.auth.AuthFailure failure){problem(response,403);return;}
                            }
                        }
                        chain.doFilter(request,response);
                    }
                },org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, com.hoopr.config.WebAppRoutes.PAGES).permitAll()
                        .requestMatchers(HttpMethod.HEAD, com.hoopr.config.WebAppRoutes.PAGES).permitAll()
                        .requestMatchers(HttpMethod.GET, com.hoopr.config.WebAppRoutes.ASSETS).permitAll()
                        .requestMatchers(HttpMethod.HEAD, com.hoopr.config.WebAppRoutes.ASSETS).permitAll()
                        .requestMatchers(com.hoopr.config.WebAppRoutes::browserPage).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/mobile/auth/register", "/api/v1/mobile/auth/login",
                                "/api/v1/mobile/auth/refresh", "/api/v1/mobile/auth/logout",
                                "/api/v1/mobile/auth/otp/request", "/api/v1/mobile/auth/otp/verify", "/api/v1/mobile/auth/registration/request", "/api/v1/mobile/auth/guest/request", "/api/v1/mobile/auth/google").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/health", "/actuator/health", "/api/v1/auth/csrf", "/api/v1/auth/google/config", "/api/v1/locations").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout", "/api/v1/auth/google",
                                "/api/v1/auth/otp/request", "/api/v1/auth/otp/verify", "/api/v1/auth/registration/request", "/api/v1/auth/guest/request").permitAll()
                        .requestMatchers("/api/v1/admin/**", "/api/v1/admin-auth/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/me").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/users/me", "/api/v1/vehicles/{id}").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/vehicles/{id}/verification", "/api/v1/vehicles/{id}/verification/documents/{kind}").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/vehicles/{id}/verification", "/api/v1/vehicles/{id}/verification/documents/{kind}").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/vehicles/{id}/verification/submit").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/vehicles").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/vehicles").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET,"/api/v1/push/config").hasAnyRole("USER","ADMIN")
                        .requestMatchers(HttpMethod.POST,"/api/v1/push/devices","/api/v1/push/devices/{id}/disable").hasAnyRole("USER","ADMIN")
                        .requestMatchers(HttpMethod.GET,"/api/v1/chat/groups","/api/v1/chat/groups/{group}/members","/api/v1/travel-preferences").hasAnyRole("USER","ADMIN")
                        .requestMatchers(HttpMethod.POST,"/api/v1/chat/groups/{group}/settings","/api/v1/chat/groups/{group}/membership","/api/v1/chat/groups/{group}/pin","/api/v1/chat/groups/{group}/read","/api/v1/travel-preferences").hasAnyRole("USER","ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/notifications", "/api/v1/chat/messages").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/chat/messages").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/group/holds", "/api/v1/group/holds/{id}/cancel", "/api/v1/group/holds/{id}/checkout", "/api/v1/group/holds/{id}/sync").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/wallet/demo", "/api/v1/wallet/options", "/api/v1/wallet", "/api/v1/wallet/transactions", "/api/v1/wallet/top-ups/{id}", "/api/v1/wallet/withdrawals/{id}").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/wallet/demo/top-ups", "/api/v1/wallet/demo/withdrawals", "/api/v1/wallet/top-ups", "/api/v1/wallet/top-ups/{id}/sync", "/api/v1/wallet/withdrawals").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/rides/me", "/api/v1/group/offers", "/api/v1/group/holds/{id}", "/api/v1/ride-discounts/next").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings/me", "/api/v1/bookings/{id}", "/api/v1/rides/{id}/bookings").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/rides/{id}/bookings", "/api/v1/bookings/{id}/cancel").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/bookings/{id}/rating").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/bookings/{id}/accept", "/api/v1/bookings/{id}/decline").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookings/{id}/payment").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/bookings/{id}/payment/order", "/api/v1/bookings/{id}/payment/verify",
                                "/api/v1/bookings/{id}/payment/sync", "/api/v1/bookings/{id}/payment/refund").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/rides", "/api/v1/rides/{id}").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/rides", "/api/v1/rides/{id}/cancel").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/rides/{id}/start", "/api/v1/rides/{id}/complete").hasAnyRole("USER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/rides/{id}", "/api/v1/rides/{id}/route").hasAnyRole("USER", "ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.bearerTokenResolver(request -> {
                    // Resource-server CSRF exemptions must never apply to cookie-auth endpoints.
                    if (request.getRequestURI().startsWith(request.getContextPath() + "/api/v1/auth/")) return null;
                    return new org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver().resolve(request);
                }).jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint((r, s, e) -> problem(s, 401))
                        .accessDeniedHandler((r, s, e) -> problem(s, 403)))
                .exceptionHandling(e -> e.authenticationEntryPoint((r, s, ex) -> problem(s, 401))
                        .accessDeniedHandler((r, s, ex) -> problem(s, 403)))
                .headers(h -> h.cacheControl(c -> { })
                        .contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; script-src 'self' https://accounts.google.com https://checkout.razorpay.com; style-src 'self' 'unsafe-inline' https://accounts.google.com; img-src 'self' data: https:; font-src 'self'; connect-src 'self' https://accounts.google.com https://*.razorpay.com https://*.razorpay.in; frame-src https://accounts.google.com https://*.razorpay.com https://*.razorpay.in; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'"))
                        .referrerPolicy(c -> c.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .addHeaderWriter(new org.springframework.security.web.header.writers.StaticHeadersWriter(
                                "Permissions-Policy", "camera=(), microphone=(), geolocation=(self)"))
                        // Observe script restrictions before enforcing them against Google/payment SDKs.
                        .addHeaderWriter(new org.springframework.security.web.header.writers.StaticHeadersWriter(
                                "Content-Security-Policy-Report-Only", "default-src 'self'; script-src 'self' https://accounts.google.com https://checkout.razorpay.com; style-src 'self' 'unsafe-inline' https://accounts.google.com; img-src 'self' data: https:; font-src 'self'; connect-src 'self' https://accounts.google.com https://*.razorpay.com https://*.razorpay.in; frame-src https://accounts.google.com https://*.razorpay.com https://*.razorpay.in; object-src 'none'; base-uri 'self'; frame-ancestors 'none'")))
                .build();
    }
    private static void problem(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status); response.setContentType("application/problem+json");
        response.setHeader("Cache-Control", "no-store");
        String title = status == 401 ? "Unauthorized" : "Forbidden";
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + title
                + "\",\"status\":" + status + ",\"detail\":\"Request is not authorized.\"}");
    }
}

