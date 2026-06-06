package com.delivery.deliveryservice.dto.delivery;

import com.delivery.deliveryservice.enums.DeliveryStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class DeliveryResponse {
    private Long deliveryId;
    private Long orderId;
    private Long restaurantId;                 // populated at delivery creation
    private String agentId;
    private DeliveryStatus status;
    private String otp;                        // shown to customer on tracking page
    private LocalDateTime estimatedTimeOfArrival;
    private String orderCreatedAt;             // order placement time — used for ETA display
    private String customerName;               // customer name — for delivery agent display
    private String deliveryAddress;            // delivery address — for delivery agent display
    private String pincode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}