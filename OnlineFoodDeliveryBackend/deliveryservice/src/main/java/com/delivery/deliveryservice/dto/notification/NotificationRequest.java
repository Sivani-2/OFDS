package com.delivery.deliveryservice.dto.notification;


import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class NotificationRequest {

    @NotBlank(message = "Order ID is required")
    private String orderId;

    @NotBlank(message = "Message is required")
    private String message;

    private String type; // SMS or EMAIL
}