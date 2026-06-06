package com.cts.payment_service.dto;

import com.cts.payment_service.model.PaymentMethod;
import com.cts.payment_service.model.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentResponse {

    private UUID paymentId;

    private PaymentMethod paymentMethod;

    private PaymentStatus paymentStatus;

    private BigDecimal amount;

    private Long orderId;

    private String transactionId;

    private String message;

    private String stripePaymentIntentId;

    private String stripeClientSecret;

    private String failureReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;


}
