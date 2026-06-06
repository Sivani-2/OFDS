package com.cts.customer_service.dto;

import com.cts.customer_service.model.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private String customerId;
    private String name;
    private String email;
    private String address;
    private Role role;
    private String tokenType;
}