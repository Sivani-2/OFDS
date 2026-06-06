package com.delivery.deliveryservice.service;



import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.otp.OtpResponse;

public interface OtpService {
    ApiResponse<OtpResponse> generateOtp(Long orderId);
    ApiResponse<Boolean> verifyOtp(Long orderId, String otpCode);
}