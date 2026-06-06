package com.cts.customer_service.controller;

import com.cts.customer_service.dto.AuthResponse;
import com.cts.customer_service.dto.LoginRequest;
import com.cts.customer_service.dto.RefreshTokenRequest;
import com.cts.customer_service.dto.RegisterRequest;
import com.cts.customer_service.security.JwtUtils;
import com.cts.customer_service.service.impl.AuthServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Validated
@Tag(name = "Authentication", description = "Register, login, token refresh and logout")
public class AuthController {

    private final AuthServiceImpl authService;
    private final JwtUtils jwtUtils;

    @Operation(
            summary     = "Register a new user",
            description = "Supports CUSTOMER, DELIVERY_AGENT and RESTAURANT_OWNER roles"
    )
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(authService.register(request));
    }

    @Operation(summary = "Login with email and password")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @Operation(summary = "Get a new access token using a valid refresh token")
    @PostMapping("/refresh-token")
    public ResponseEntity<AuthResponse> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refreshToken(request));
    }

    @Operation(
            summary     = "Logout — invalidates the refresh token",
            description = "Requires a valid Bearer token in the Authorization header"
    )
    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
            @RequestHeader("Authorization") String authHeader) {

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Missing or malformed Authorization header"));
        }

        String token = authHeader.substring(7);


        if (!jwtUtils.isTokenValid(token)) {
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid or expired token"));
        }

        // Extract customerId directly from the token — safe because token is validated above
        UUID customerId = UUID.fromString(jwtUtils.extractCustomerId(token));
        authService.logout(String.valueOf(customerId));

        log.info("Customer {} logged out successfully", customerId);

        return ResponseEntity
                .ok(Map.of("message", "Logged out successfully"));
    }

    @Operation(
            summary     = "Validate JWT — called internally by the API Gateway only",
            description = "Not meant for direct client use. Returns user identity on success."
    )
    @GetMapping("/validate")
    public ResponseEntity<Map<String, Object>> validateToken(
            @RequestHeader("Authorization") String authHeader) {

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("Validation attempted with missing or malformed Authorization header");
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("valid", false, "message", "Missing or malformed token"));
        }

        String token = authHeader.substring(7);

        if (!jwtUtils.isTokenValid(token)) {
            log.warn("Token validation failed — invalid or expired token");
            return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("valid", false, "message", "Invalid or expired token"));
        }

        String customerId = jwtUtils.extractCustomerId(token);
        String role       = jwtUtils.extractRole(token);

        log.debug("Token validated successfully for customerId={} role={}", customerId, role);

        return ResponseEntity.ok(Map.of(
                "valid",      true,
                "customerId", customerId,
                "role",       role
        ));
    }
}