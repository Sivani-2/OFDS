package com.cts.customer_service.controller;


import com.cts.customer_service.dto.CustomerProfileResponse;
import com.cts.customer_service.dto.UpdateProfileRequest;
import com.cts.customer_service.model.Customer;
import com.cts.customer_service.service.impl.CustomerServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
@Tag(name = "Customer Profile", description = "Profile management and internal endpoints")
@SecurityRequirement(name = "bearerAuth")
public class CustomerController {

    private final CustomerServiceImpl customerService;

    @Operation(summary = "Get my profile")
    @GetMapping("/me")
    public ResponseEntity<CustomerProfileResponse> getMyProfile(
            @AuthenticationPrincipal Customer customer) {
        return ResponseEntity.ok(
                customerService.getProfile(customer.getCustomerId()));
    }

    @Operation(summary = "Update my profile — name, phone, address only")
    @PutMapping("/me")
    public ResponseEntity<CustomerProfileResponse> updateMyProfile(
            @AuthenticationPrincipal Customer customer, @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(
                customerService.updateProfile(customer.getCustomerId(), request));
    }

    @Operation(summary = "Deactivate my account")
    @DeleteMapping("/me")
    public ResponseEntity<Void> deactivateAccount(
            @AuthenticationPrincipal Customer customer) {
        customerService.deactivateAccount(customer.getCustomerId());
        return ResponseEntity.noContent().build();
    }


    @Operation(summary = "[Internal] Get customer by ID — used by order-service")
    @GetMapping("/internal/{customerId}")
    public ResponseEntity<CustomerProfileResponse> getCustomerInternal(
            @PathVariable String customerId) {
        return ResponseEntity.ok(
                customerService.getCustomerByIdInternal(customerId));
    }

    @Operation(summary = "[Internal] Get all active delivery agents — used by order-service")
    @GetMapping("/internal/delivery-agents")
    @PreAuthorize("hasAnyRole('ADMIN', 'RESTAURANT_OWNER')")
    public ResponseEntity<List<CustomerProfileResponse>> getDeliveryAgents() {
        return ResponseEntity.ok(customerService.getDeliveryAgents());
    }

    @Operation(summary = "[Internal] Get all restaurant owners")
    @GetMapping("/internal/restaurant-owners")
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<List<CustomerProfileResponse>> getRestaurantOwners() {
        return ResponseEntity.ok(customerService.getRestaurantOwners());
    }

    @Operation(summary = "[Admin] Get all customers")
    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CustomerProfileResponse>> getAllCustomers() {
        return ResponseEntity.ok(customerService.getAllCustomers());
    }

    @Operation(summary = "[Admin] Deactivate (soft-delete) any customer")
    @DeleteMapping("/admin/{customerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteCustomerByAdmin(@PathVariable String customerId) {
        customerService.deleteCustomerByAdmin(customerId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "[Admin] Reactivate a deactivated customer")
    @PutMapping("/admin/{customerId}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> reactivateCustomerByAdmin(@PathVariable String customerId) {
        customerService.reactivateCustomerByAdmin(customerId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "[Admin] Approve a delivery agent")
    @PutMapping("/admin/{customerId}/approve-agent")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> approveAgentByAdmin(@PathVariable String customerId) {
        customerService.approveAgentByAdmin(customerId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "[Admin] Update any customer's profile")
    @PutMapping("/admin/{customerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CustomerProfileResponse> updateCustomerByAdmin(
            @PathVariable String customerId,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(customerService.updateCustomerByAdmin(customerId, request));
    }
}