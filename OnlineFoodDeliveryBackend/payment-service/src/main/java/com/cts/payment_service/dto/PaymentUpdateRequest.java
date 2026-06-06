package com.cts.payment_service.dto;

import com.cts.payment_service.model.PaymentStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentUpdateRequest {

    @NotNull(message = "Payment status must not be null")
    private PaymentStatus paymentStatus;

    private String transactionId;

    private String failureReason;

    private String gatewayResponse;
}