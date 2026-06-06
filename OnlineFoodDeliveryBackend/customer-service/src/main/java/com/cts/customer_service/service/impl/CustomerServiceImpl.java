package com.cts.customer_service.service.impl;

import com.cts.customer_service.dto.CustomerProfileResponse;
import com.cts.customer_service.dto.UpdateProfileRequest;
import com.cts.customer_service.exception.UserNotFoundException;
import com.cts.customer_service.model.Customer;
import com.cts.customer_service.model.Role;
import com.cts.customer_service.repository.CustomerRepository;
import com.cts.customer_service.service.CustomerService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerServiceImpl implements CustomerService {

     private final CustomerRepository customerRepository;

     @Override
     public CustomerProfileResponse getProfile(String customerId) {
         Customer customer=findActiveCustomer(customerId);
         return mapToProfile(customer);
     }

     @Override
     public CustomerProfileResponse updateProfile(String customerId, UpdateProfileRequest request) {
         Customer customer=findActiveCustomer(customerId);

         if(request.getName() != null) customer.setName(request.getName());
         if(request.getPhone() != null) customer.setPhone(request.getPhone());
         if(request.getAddress()!=null) customer.setAddress(request.getAddress());
         return mapToProfile(customerRepository.save(customer));
     }


     @Override
     @Transactional
     public void deactivateAccount(String customerId) {
        Customer customer = findActiveCustomer(customerId);
        customer.setActive(false);
        customerRepository.save(customer);
        log.info("Customer account deactivated: customerId={}", customerId);
     }



    public CustomerProfileResponse getCustomerByIdInternal(String customerId) {
        return mapToProfile(customerRepository.findById(customerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "Customer not found: " + customerId)));
    }

    public List<CustomerProfileResponse> getDeliveryAgents() {
        return customerRepository.findByRole(Role.DELIVERY_AGENT)
                .stream()
                .filter(c -> c.isActive() && c.isApproved())
                .map(this::mapToProfile)
                .toList();
    }

    public List<CustomerProfileResponse> getRestaurantOwners() {
        return customerRepository.findByRole(Role.RESTAURANT_OWNER)
                .stream()
                .filter(Customer::isActive)
                .map(this::mapToProfile)
                .toList();
    }


    public List<CustomerProfileResponse> getAllCustomers() {
        return customerRepository.findAll()
                .stream()
                .map(this::mapToProfile)
                .toList();
    }

    @Transactional
    public void reactivateCustomerByAdmin(String customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new UserNotFoundException("Customer not found: " + customerId));
        customer.setActive(true);
        customerRepository.save(customer);
        log.info("Customer reactivated by admin: customerId={}", customerId);
    }

    @Transactional
    public void approveAgentByAdmin(String customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new UserNotFoundException("Customer not found: " + customerId));
        customer.setApproved(true);
        customerRepository.save(customer);
        log.info("Delivery agent approved by admin: customerId={}", customerId);
    }

    @Transactional
    public void deleteCustomerByAdmin(String customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new UserNotFoundException("Customer not found: " + customerId));
        customer.setActive(false);
        customerRepository.save(customer);
        log.info("Customer deactivated by admin: customerId={}", customerId);
    }

    @Transactional
    public CustomerProfileResponse updateCustomerByAdmin(String customerId, UpdateProfileRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new UserNotFoundException("Customer not found: " + customerId));
        if (request.getName()    != null) customer.setName(request.getName());
        if (request.getPhone()   != null) customer.setPhone(request.getPhone());
        if (request.getAddress() != null) customer.setAddress(request.getAddress());
        return mapToProfile(customerRepository.save(customer));
    }

    private  Customer findActiveCustomer(String customerId) {
         Customer customer=customerRepository.findById(customerId).orElseThrow(()-> new UserNotFoundException("Customer not found " + customerId));
         if (!customer.isActive()) {
             throw new UserNotFoundException("Account is deactivated: " + customerId);
         }
         return customer;
     }


     private CustomerProfileResponse mapToProfile(Customer customer) {
         return CustomerProfileResponse.builder()
                 .customerId(customer.getCustomerId())
                 .name(customer.getName())
                 .phone(customer.getPhone())
                 .email(customer.getEmail())
                 .address(customer.getAddress())
                 .role(customer.getRole())
                 .active(customer.isActive())
                 .approved(customer.isApproved())
                 .createdAt(customer.getCreatedAt())
                 .build();
     }
}
