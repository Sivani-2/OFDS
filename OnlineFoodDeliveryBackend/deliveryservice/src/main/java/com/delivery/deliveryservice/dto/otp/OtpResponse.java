package com.delivery.deliveryservice.dto.otp;


import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class OtpResponse {
    private Long orderId;
    private String otpCode;
    private LocalDateTime expiryTime;
}