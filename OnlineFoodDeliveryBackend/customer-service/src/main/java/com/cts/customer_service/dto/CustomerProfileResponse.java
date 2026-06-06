package com.cts.customer_service.dto;

import com.cts.customer_service.model.Role;
import lombok.*;

import java.time.LocalDateTime;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerProfileResponse {
    private String customerId;
    private String name;
    private String email;
    private String phone;
    private String address;
    private Role role;
    private boolean active;
    private boolean approved;
    private LocalDateTime createdAt;
}
