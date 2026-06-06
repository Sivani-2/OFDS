package com.delivery.deliveryservice.dto.delivery;


import com.delivery.deliveryservice.enums.DeliveryStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateStatusRequest {

    @NotNull(message = "Status is required")
    private DeliveryStatus status;

    // Mandatory only when status = DELIVERED
    private String otp;
}