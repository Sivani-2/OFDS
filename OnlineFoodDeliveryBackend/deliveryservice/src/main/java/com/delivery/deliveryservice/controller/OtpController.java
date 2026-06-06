package com.delivery.deliveryservice.controller;

import com.delivery.deliveryservice.dto.common.ApiResponse;
import com.delivery.deliveryservice.dto.otp.OtpResponse;
import com.delivery.deliveryservice.dto.otp.OtpVerifyRequest;
import com.delivery.deliveryservice.service.OtpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/otp")
@RequiredArgsConstructor
@Slf4j
@Tag(
        name = "OTP",
        description = "Manages OTP generation and verification for delivery confirmation. " +
                "OTP is a 6-digit code generated using SecureRandom, " +
                "valid for 30 minutes and single-use. " +
                "Customer provides OTP to delivery agent to confirm receipt."
)
public class OtpController {

    private final OtpService otpService;

    @Operation(
            summary     = "Generate OTP for an order",
            description = "Generates a 6-digit OTP for the given orderId using SecureRandom. " +
                    "Stores the OTP in otp_details table with a 30-minute expiry and used=false. " +
                    "Internally called by DeliveryService on delivery creation — " +
                    "this endpoint can also be used to regenerate an OTP manually " +
                    "if the customer didn't receive it. " +
                    "Each call creates a new OTP — the latest one is used for verification."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "OTP generated successfully — returns OTP code and expiry time",
                    content      = @Content(schema = @Schema(implementation = OtpResponse.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description  = "orderId is missing or invalid"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @PostMapping("/generate")
    public ResponseEntity<ApiResponse<OtpResponse>> generateOtp(
            @Parameter(
                    description = "The order ID to generate OTP for",
                    required    = true,
                    example     = "3"
            )
            @RequestParam Long orderId) {
        log.info("POST /api/otp/generate - orderId={}", orderId);
        return ResponseEntity.ok(otpService.generateOtp(orderId));
    }

    @Operation(
            summary     = "Verify OTP for delivery confirmation",
            description = "Verifies the OTP submitted by the delivery agent against the stored OTP. " +
                    "Three validations are performed: " +
                    "(1) OTP must match exactly, " +
                    "(2) OTP must not be expired — valid for 30 minutes from generation, " +
                    "(3) OTP must not have been used before — single-use enforced via used=true flag. " +
                    "On success, marks the OTP as used. " +
                    "This endpoint is called internally by DeliveryService " +
                    "when status is updated to DELIVERED."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "OTP verified successfully — returns true",
                    content      = @Content(schema = @Schema(implementation = Boolean.class))
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description  = "OTP verification failed — returns false with error message " +
                            "(Invalid OTP / OTP expired / OTP already used)"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description  = "orderId or otpCode is missing"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description  = "Missing or invalid Bearer token"
            )
    })
    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<Boolean>> verifyOtp(
            @Valid @RequestBody OtpVerifyRequest request) {
        log.info("POST /api/otp/verify - orderId={}", request.getOrderId());
        return ResponseEntity.ok(
                otpService.verifyOtp(request.getOrderId(), request.getOtpCode()));
    }
}