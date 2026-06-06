package com.cts.customer_service.service;

import com.cts.customer_service.dto.AuthResponse;
import com.cts.customer_service.dto.LoginRequest;
import com.cts.customer_service.dto.RefreshTokenRequest;
import com.cts.customer_service.dto.RegisterRequest;
import com.cts.customer_service.model.Customer;

import java.util.UUID;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    AuthResponse refreshToken(RefreshTokenRequest request); // Add this
    void logout(String customerId);

}
