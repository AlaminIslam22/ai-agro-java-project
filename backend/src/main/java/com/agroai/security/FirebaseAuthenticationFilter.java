package com.agroai.security;

import com.agroai.dto.ApiResponse;
import com.agroai.exception.DatabaseUnavailableException;
import com.agroai.exception.FirebaseAuthenticationException;
import com.agroai.model.AccountStatus;
import com.agroai.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class FirebaseAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(FirebaseAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final FirebaseTokenVerifier tokenVerifier;
    private final FirebaseAuthenticationEntryPoint authenticationEntryPoint;
    private final UserRepository userRepository;

    public FirebaseAuthenticationFilter(FirebaseTokenVerifier tokenVerifier,
                                        FirebaseAuthenticationEntryPoint authenticationEntryPoint,
                                        UserRepository userRepository) {
        this.tokenVerifier = tokenVerifier;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String idToken = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (idToken.isEmpty()) {
            authenticationEntryPoint.commence(request, response,
                    new FirebaseAuthenticationException("Bearer token is empty", "EMPTY_TOKEN"));
            return;
        }

        try {
            FirebaseUserDetails userDetails = tokenVerifier.verifyToken(idToken);

            // Active suspension check on all authenticated requests (Section 4.4 of plan)
            if (userRepository != null) {
                userRepository.findPrivateProfile(userDetails.getUid()).ifPresent(profile -> {
                    if (profile.getAccountStatus() != AccountStatus.ACTIVE) {
                        throw new FirebaseAuthenticationException(
                                "Your AgroAI account is not active.", "ACCOUNT_SUSPENDED");
                    }
                });
            }

            FirebaseAuthenticationToken authentication = new FirebaseAuthenticationToken(userDetails, idToken);
            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("Authenticated user uid={} on request {}", userDetails.getUid(), request.getRequestURI());
            filterChain.doFilter(request, response);
        } catch (FirebaseAuthenticationException ex) {
            SecurityContextHolder.clearContext();
            authenticationEntryPoint.commence(request, response, ex);
        } catch (DatabaseUnavailableException ex) {
            // Security filters run before @RestControllerAdvice, so handle DB outages explicitly
            // instead of letting them bubble into a generic HTTP 500 Internal Server Error.
            SecurityContextHolder.clearContext();
            boolean quota = isQuotaExceeded(ex);
            log.error("Database unavailable during auth filter on {} (quotaExceeded={}): {}",
                    request.getRequestURI(), quota, ex.getMessage());
            String message = quota
                    ? "Database quota temporarily exceeded. Please wait for quota reset or upgrade the database tier."
                    : "Database service is currently unavailable. Please try again shortly.";
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(OBJECT_MAPPER.writeValueAsString(ApiResponse.failure(message)));
        }
    }

    private static boolean isQuotaExceeded(Throwable ex) {
        Throwable cur = ex;
        int depth = 0;
        while (cur != null && depth++ < 8) {
            String msg = cur.getMessage();
            if (msg != null) {
                String upper = msg.toUpperCase();
                if (upper.contains("RESOURCE_EXHAUSTED") || upper.contains("QUOTA EXCEEDED")) {
                    return true;
                }
            }
            cur = cur.getCause();
        }
        return false;
    }
}
