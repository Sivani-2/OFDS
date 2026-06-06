package com.cts.customer_service.service.impl;

import com.cts.customer_service.dto.AuthResponse;
import com.cts.customer_service.dto.LoginRequest;
import com.cts.customer_service.dto.RefreshTokenRequest;
import com.cts.customer_service.dto.RegisterRequest;
import com.cts.customer_service.exception.InvalidCredentialsException;
import com.cts.customer_service.exception.UserAlreadyExistsException;
import com.cts.customer_service.model.Customer;
import com.cts.customer_service.model.RefreshToken;
import com.cts.customer_service.model.Role;
import com.cts.customer_service.repository.CustomerRepository;
import com.cts.customer_service.repository.RefreshTokenRepository;
import com.cts.customer_service.security.JwtUtils;
import com.cts.customer_service.service.AuthService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    @Value("${jwt.refresh-expiration}")
    private long refreshExpiration;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (customerRepository.existsByEmail(request.getEmail())) {
            throw new UserAlreadyExistsException(
                    "Email already registered: " + request.getEmail());
        }
        if (customerRepository.existsByPhone(request.getPhone())) {
            throw new UserAlreadyExistsException(
                    "Phone number already registered: " + request.getPhone());
        }

        Customer customer = Customer.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .address(request.getAddress())
                .role(request.getRole())
                .active(true)
                .approved(request.getRole() != Role.DELIVERY_AGENT)
                .build();

        customer = customerRepository.save(customer);
        log.info("New customer registered: email={}, role={}", customer.getEmail(), customer.getRole());

        String accessToken = jwtUtils.generateAccessToken(customer);
        String refreshToken = createRefreshToken(customer);

        return buildAuthResponse(customer, accessToken, refreshToken);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        Customer customer = customerRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!customer.isActive()) {
            throw new InvalidCredentialsException("Account is deactivated. Contact support.");
        }

        if (!passwordEncoder.matches(request.getPassword(), customer.getPassword())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        refreshTokenRepository.deleteByCustomer(customer);

        String accessToken = jwtUtils.generateAccessToken(customer);
        String refreshToken = createRefreshToken(customer);

        log.info("Customer logged in: email={}", customer.getEmail());
        return buildAuthResponse(customer, accessToken, refreshToken);
    }

    @Override
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        RefreshToken stored = refreshTokenRepository
                .findByToken(request.getRefreshToken())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid refresh token"));

        if (stored.isExpired()) {
            refreshTokenRepository.delete(stored);
            throw new InvalidCredentialsException("Refresh token expired. Please login again.");
        }

        Customer customer = stored.getCustomer();
        String newAccessToken = jwtUtils.generateAccessToken(customer);

        return buildAuthResponse(customer, newAccessToken, stored.getToken());
    }

    @Override
    @Transactional
    public void logout(String customerId) {
        customerRepository.findById(customerId).ifPresent(customer -> {
            refreshTokenRepository.deleteByCustomer(customer);
            log.info("Customer logged out: customerId={}",customerId);
        });
    }


    private String createRefreshToken(Customer customer) {

        RefreshToken refreshToken = refreshTokenRepository
                .findByCustomer(customer)
                .orElse(RefreshToken.builder().customer(customer).build());
        refreshToken.setToken(UUID.randomUUID().toString());
        refreshToken.setExpiryDate(Instant.now().plusMillis(refreshExpiration));

        return refreshTokenRepository.save(refreshToken).getToken();
    }

    private AuthResponse buildAuthResponse(Customer customer,
                                           String accessToken,
                                           String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .customerId(customer.getCustomerId())
                .name(customer.getName())
                .email(customer.getEmail())
                .address(customer.getAddress())
                .role(customer.getRole())
                .tokenType("Bearer")
                .build();
    }
}