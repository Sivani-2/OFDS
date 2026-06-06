package com.delivery.deliveryservice.dto.otp;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OtpVerifyRequest {

    @NotNull(message = "Order ID is required")
    private Long orderId;

    @NotBlank(message = "OTP code is required")
    private String otpCode;
}