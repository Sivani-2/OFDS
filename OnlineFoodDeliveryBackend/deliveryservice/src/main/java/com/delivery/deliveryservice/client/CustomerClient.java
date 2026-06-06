package com.delivery.deliveryservice.client;

import com.delivery.deliveryservice.dto.clientresponse.CustomerResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "CUSTOMER-SERVICE", path = "/api/v1/customers")
public interface CustomerClient {

    @GetMapping("/internal/{customerId}")
    CustomerResponse getCustomerById(@PathVariable String customerId);
}