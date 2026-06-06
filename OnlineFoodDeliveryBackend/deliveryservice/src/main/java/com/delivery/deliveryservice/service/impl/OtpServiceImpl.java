package com.delivery.deliveryservice.service.impl;



import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.otp.OtpResponse;
import com.delivery.deliveryservice.entity.OtpEntity;
import com.delivery.deliveryservice.repository.OtpRepository;
import com.delivery.deliveryservice.service.OtpService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpServiceImpl implements OtpService {

    private final OtpRepository otpRepository;

    @Value("${otp.expiry-minutes}")
    private int otpExpiryMinutes;

    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    @Transactional
    public ApiResponse<OtpResponse> generateOtp(Long orderId) {
        log.info("Generating OTP for orderId={}", orderId);

        String otpCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        LocalDateTime expiryTime = LocalDateTime.now().plusMinutes(otpExpiryMinutes);

        OtpEntity otpEntity = OtpEntity.builder()
                .orderId(orderId)
                .otpCode(otpCode)
                .expiryTime(expiryTime)
                .used(false)
                .build();

        otpRepository.save(otpEntity);
        log.info("OTP saved for orderId={}, expiresAt={}", orderId, expiryTime);

        return ApiResponse.success("OTP generated successfully",
                OtpResponse.builder()
                        .orderId(orderId)
                        .otpCode(otpCode)
                        .expiryTime(expiryTime)
                        .build());
    }

    @Override
    @Transactional
    public ApiResponse<Boolean> verifyOtp(Long orderId, String otpCode) {
        log.info("Verifying OTP for orderId={}", orderId);

        OtpEntity otp = otpRepository.findTopByOrderIdOrderByOtpIdDesc(orderId)
                .orElseThrow(() -> {
                    log.error("No OTP found for orderId={}", orderId);
                    return new RuntimeException("No OTP found for orderId: " + orderId);
                });

        if (otp.isUsed()) {
            log.warn("OTP already used for orderId={}", orderId);
            return ApiResponse.failure("OTP has already been used");
        }

        if (LocalDateTime.now().isAfter(otp.getExpiryTime())) {
            log.warn("OTP expired for orderId={}", orderId);
            return ApiResponse.failure("OTP has expired");
        }

        if (!otp.getOtpCode().equals(otpCode)) {
            log.warn("Invalid OTP entered for orderId={}", orderId);
            return ApiResponse.failure("Invalid OTP");
        }

        otp.setUsed(true);
        otpRepository.save(otp);
        log.info("OTP verified successfully for orderId={}", orderId);

        return ApiResponse.success("OTP verified successfully", Boolean.TRUE);
    }
}