package com.delivery.deliveryservice.client;

import com.delivery.deliveryservice.dto.clientresponse.OrderResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "ORDER-MANAGEMENT-SERVICE", path = "/api/orders")
public interface OrderClient {

    @GetMapping("/{orderId}")
    OrderResponse getOrderById(@PathVariable Long orderId);

    @PutMapping("/{orderId}/status")
    OrderResponse updateOrderStatus(@PathVariable Long orderId, @RequestParam String status);
}
