package com.delivery.deliveryservice.dto.delivery;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CreateDeliveryRequest {

    @NotNull(message = "Order ID is required")
    private Long orderId;

    @NotNull(message = "Agent ID is required")
    private String agentId;

    private LocalDateTime estimatedTimeOfArrival;

    // Optional — frontend sends these so they are stored on the delivery row
    private Long restaurantId;
    private String customerName;
    private String deliveryAddress;
    private String pincode;
    private String orderCreatedAt;
}