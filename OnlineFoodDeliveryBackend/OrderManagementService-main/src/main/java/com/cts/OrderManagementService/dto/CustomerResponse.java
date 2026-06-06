package com.cts.OrderManagementService.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerResponse {
    private String customerId;
    private String name;
    private String email;
    private String phone;
    private String address;
    private String role;
}
