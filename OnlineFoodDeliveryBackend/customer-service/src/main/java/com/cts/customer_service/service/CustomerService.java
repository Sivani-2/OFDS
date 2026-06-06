package com.cts.customer_service.service;

import com.cts.customer_service.dto.CustomerProfileResponse;
import com.cts.customer_service.dto.UpdateProfileRequest;

public interface CustomerService {
    CustomerProfileResponse getProfile(String customerId);
    CustomerProfileResponse updateProfile(String customerId, UpdateProfileRequest request);
    void deactivateAccount(String customerId);
    void reactivateCustomerByAdmin(String customerId);
    void approveAgentByAdmin(String customerId);
}
